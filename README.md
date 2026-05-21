# Research: Better Pin

A research project comparing how **iOS** and **Android** enforce TLS certificate
pinning. Each platform contains a small test app that attempts an HTTPS request
to a host using a deliberately-chosen pin configuration. By building and running
every configuration, we can observe exactly which pin combinations a platform
accepts, rejects, or silently ignores — and how the two platforms differ.

Both platforms pin against the same host (`captive.apple.com` by default) using
**SPKI SHA‑256** pins (base64-encoded SHA‑256 of the certificate's
`SubjectPublicKeyInfo`), which is the format both `NSPinnedDomains`
(iOS App Transport Security) and Android's Network Security Config use.

---

## ⚠️ Run `updatePins.py` first

> **The pins committed to this repo are tied to the certificate chain that the
> host served when they were last generated.** Server certificates rotate, so
> the stored pins will eventually go stale and *every* test will fail for the
> wrong reason (a stale pin rather than the behavior under test).
>
> **Before building or running any iOS or Android test target, regenerate the
> pins:**
>
> ```bash
> ./updatePins.py
> ```
>
> This fetches the live certificate chain and rewrites the iOS `Info.plist`
> files and the Android per-flavor `network_security_config.xml` +
> `test_metadata.json` files so the "valid" pins actually match the current
> server. The "invalid"/"zero" pins are derived from the live chain too, so
> they also need to be regenerated to stay meaningful.

### `updatePins.py` usage

```bash
./updatePins.py [hostname]        # regenerate all test files for hostname
                                  # (default: captive.apple.com)
./updatePins.py -p [hostname]     # print the CN chain (for CN-based pinning), don't write files
./updatePins.py --print-chain     # same as -p
```

**Requirements:** Python 3 and the `openssl` CLI (used to fetch the chain and
extract SPKI/CN data). The script connects to `hostname:443` over `openssl
s_client`.

**What it writes:** for every test type defined in the script's `TestType`
enum, it regenerates:

- **iOS:** `iOS/Test-TLS-Pinning-<Name>-Info.plist` — populates
  `NSAppTransportSecurity → NSPinnedDomains` (`NSPinnedCAIdentities` /
  `NSPinnedLeafIdentities`) plus an `AppTestValues` dictionary the app reads to
  display the expected vs. configured pins.
- **Android:** `Android/app/src/<flavor>/res/xml/network_security_config.xml`
  (the `<pin-set>` / `<trust-anchors>`) and a companion
  `res/raw/test_metadata.json` the app parses to drive its UI. Trust-anchor
  tests also write `res/raw/anchor_cert.crt`.

How a "valid" pin is made invalid: the script case-swaps the first character of
the real pin (`invalidate()`), or substitutes an all-zero pin
(`AAAA…=`) for the "zero" variants.

---

## Test matrix

The same conceptual matrix is realized on both platforms. iOS expresses CA pins
via `NSPinnedCAIdentities` and leaf pins via `NSPinnedLeafIdentities`; Android
expresses both as `<pin>` entries in a `<pin-set>`, optionally alongside a
`<trust-anchors>` certificate. Trust-anchor variants are Android-specific
research cases (iOS has no direct equivalent, so they collapse onto the closest
iOS pin configuration).

| Test type (`TestType`) | Description | iOS plist / scheme | Android flavor |
|---|---|---|---|
| `ALL_VALID` | Valid root pin + valid leaf pin | `AllValid` | `allValid` |
| `ROOT_VALID_LEAF_ZERO` | Valid root pin + all-zero leaf pin | `LeafZero` | `leafZero` |
| `ROOT_ZERO_LEAF_VALID` | All-zero root pin + valid leaf pin | `RootZero` | `rootZero` |
| `ROOT_INVALID_LEAF_INVALID` | Invalid root pin + invalid leaf pin | `Invalid` / `AllInvalid` scheme | `allInvalid` |
| `ROOT_ONLY_VALID` | Valid root pin only (no leaf pin) | `RootOnly` | `rootPinOnly` |
| `ROOT_ONLY_INVALID` | Invalid root pin only | `RootOnlyInvalid` | `rootPinOnlyInvalid` |
| `LEAF_ONLY_VALID` | Valid leaf pin only (no root pin) | `LeafOnly` | `leafPinOnly` |
| `LEAF_ONLY_INVALID` | Invalid leaf pin only | `LeafOnlyInvalid` | `leafPinOnlyInvalid` |
| `TRUST_ANCHOR_LEAF_VALID` | Custom trust anchor + valid leaf pin | *(maps to root+leaf valid)* | `trustAnchorLeafValid` |
| `TRUST_ANCHOR_LEAF_INVALID` | Custom trust anchor + invalid leaf pin | *(maps to root valid, leaf zero)* | `trustAnchorLeafInvalid` |
| `TRUST_ANCHOR_MULTIPLE_LEAF` | Trust anchor + valid leaf + zero leaf (OR semantics) | `RootMultiLeaf` | `trustAnchorLeafMultiple` |

> **Note on counts:** Android has **11** product flavors (one per test type).
> iOS ships **9** schemes — the three trust-anchor research cases either map
> onto an existing iOS pin configuration or are realized as the
> `RootMultiLeaf` case, since iOS folds a trust anchor into
> `NSPinnedCAIdentities` rather than treating it separately.

Each test reports two outcomes you compare across platforms:
- **Connection succeeds** — the platform accepted the configured pins.
- **Connection fails** (`SSLPeerUnverifiedException` / NSURLError) — the
  platform rejected the chain against the configured pins.

---

## iOS target — `iOS/Test-TLS-Pinning`

A SwiftUI app (`Test-TLS-Pinning.xcodeproj`). Each test configuration is its own
**target/scheme** with a dedicated `Info.plist` (selected via `INFOPLIST_FILE`).
The app reads `AppTestValues` from its `Info.plist` to display the host and the
expected/configured pins, then a **Test** button issues an
`URLSession`/`.ephemeral` request to `https://<host>/`. Pinning itself is
enforced by ATS via `NSAppTransportSecurity → NSPinnedDomains` — the app does no
manual pin checking.

**Schemes** (`xcshareddata/xcschemes/`):
`Test-TLS-Pinning-AllValid`, `-AllInvalid`, `-LeafOnly`, `-LeafOnlyInvalid`,
`-LeafZero`, `-RootMultiLeaf`, `-RootOnly`, `-RootOnlyInvalid`, `-RootZero`.

**Run:**
1. `./updatePins.py` (from repo root) to refresh the plists.
2. Open `iOS/Test-TLS-Pinning.xcodeproj` in Xcode.
3. Select the scheme for the test you want, build/run, tap **Test**.

Or from the command line, e.g.:
```bash
xcodebuild -project iOS/Test-TLS-Pinning.xcodeproj \
  -scheme Test-TLS-Pinning-AllValid \
  -destination 'platform=iOS Simulator,name=iPhone 16' build
```

Key files:
- `Test-TLS-Pinning/ContentView.swift` — UI + the `URLSession` test request.
- `Test-TLS-Pinning/Test_TLS_PinningApp.swift` — app entry point.
- `Test-TLS-Pinning-<Name>-Info.plist` — per-target pinning config
  (**generated by `updatePins.py`**).

---

## Android target — `Android/`

A Kotlin/Gradle app (`namespace com.austinsoft.test_tls_pinning`). Each test
configuration is a **product flavor** in the `pinning` flavor dimension (see
`app/build.gradle.kts`), each with its own `applicationIdSuffix` and app name so
multiple variants can be installed side-by-side.

Unlike iOS, the app validates pins **manually** in
`TlsTestManager` using a custom `X509TrustManager`: it first runs the default
system trust check, then compares the configured leaf/root SPKI pins against the
served chain. The configuration comes from each flavor's
`res/raw/test_metadata.json` (parsed by `TlsConfigParser`), and a
`network_security_config.xml` is also emitted per flavor.

**Flavors:** `allValid`, `leafZero`, `rootZero`, `allInvalid`, `leafPinOnly`,
`rootPinOnly`, `leafPinOnlyInvalid`, `rootPinOnlyInvalid`, `trustAnchorLeafValid`,
`trustAnchorLeafInvalid`, `trustAnchorLeafMultiple`.

**Run:**
1. `./updatePins.py` (from repo root) to refresh the NSC + metadata files.
2. Build/install a flavor, e.g.:
   ```bash
   cd Android
   ./gradlew installAllValidDebug
   ```
   (Flavor-specific tasks follow the pattern `install<Flavor>Debug` /
   `assemble<Flavor>Debug`.)
3. Launch the installed app and tap the test button.

Key files:
- `app/build.gradle.kts` — declares the 11 product flavors.
- `app/src/main/java/.../TlsTestManager.kt` — the pinning trust manager + request.
- `app/src/main/java/.../TlsConfigParser.kt`, `TlsConfig.kt` — read `test_metadata.json`.
- `app/src/main/java/.../MainActivity.kt`, `TlsPinningViewModel.kt`, `TestResult.kt` — UI/state.
- `app/src/<flavor>/res/xml/network_security_config.xml`,
  `app/src/<flavor>/res/raw/test_metadata.json`,
  `app/src/<flavor>/res/raw/anchor_cert.crt` — per-flavor config
  (**generated by `updatePins.py`**).

---

## Typical workflow

1. **`./updatePins.py`** — always do this first (and re-run whenever tests start
   failing unexpectedly; the server cert may have rotated).
2. Pick a platform and a test configuration (scheme on iOS, flavor on Android).
3. Build, run, tap **Test**.
4. Record whether the connection succeeded or failed, and compare iOS vs.
   Android behavior for the same configuration.
