#!/usr/bin/env python3 -uB
# Copyright (c) 2026 AustinSoft.com

import os
import subprocess
import base64
import hashlib
import argparse
import plistlib
from enum import Enum
import xml.etree.ElementTree as ET
import json

# Used when generating the Android test UI metadata, defined here so it's
# functionality and usage is obvious
ANDROID_METADATA_FILENAME = 'test_metadata.json'

def get_subject_field(subject_output, field_name):
    for line in subject_output.strip().split('\n'):
        line = line.strip()
        if line.startswith(field_name):
            return line.split('=', 1)[1].strip()
    return None

def getCerts(hostname):
    certOutput = subprocess.run(
        [
            'openssl',
            's_client',
            '-connect',
            hostname + ':443',
            '-showcerts',
            '-verify_quiet',
            '-no-interactive'
        ],
        input='Q\n',
        capture_output=True,
        encoding='utf-8',
        timeout=10
    ).stdout
    certPEMs = []
    currentCert = None
    for line in certOutput.split('\n'):
        if currentCert is None and line == '-----BEGIN CERTIFICATE-----':
            currentCert = line
        elif currentCert is not None:
            currentCert += '\n' + line
            if line == '-----END CERTIFICATE-----':
                certPEMs.append(currentCert)
                currentCert = None
    if currentCert is not None:
        print('Current cert is not None')
        exit(1)
    # Return certs in root->leaf order
    certPEMs.reverse()
    return certPEMs

def spki_pin(pemStr):
    # Extract SubjectPublicKeyInfo DER bytes via openssl
    spki_der = subprocess.check_output(
        [
            'openssl',
            'x509',
            '-pubkey',
            '-noout'
        ],
        input=pemStr.encode(encoding='utf-8')
    )
    # pipe through pkey to get DER
    der = subprocess.check_output(
        [
            'openssl',
            'pkey',
            '-pubin',
            '-outform',
            'DER'
        ],
        input=spki_der
    )
    digest = hashlib.sha256(der).digest()
    return base64.b64encode(digest).decode()

def cn_pin(pemStr):
    # Extract CN via openssl
    subject = str(
        subprocess.check_output(
            [
                'openssl',
                'x509',
                '-subject',
                '-nameopt',
                'multiline,space_eq',
                '-noout'
            ],
            input=pemStr.encode(encoding='utf-8')
        ),
        encoding='utf8'
    )
    return get_subject_field(subject, 'commonName')

parser = argparse.ArgumentParser(
    prog='updatePins.py',
    description='Updates pins for tests, or displays CN chain'
)
parser.add_argument(
    '-p',
    '--print-chain',
    action='store_true',
    default=False,
    help='Print the CN chain to use for CN-based pinning',
    dest='print_chain'
)
parser.add_argument(
    'hostname',
    nargs='?',
    default='captive.apple.com',
    help='Hostname to check'
)

args = parser.parse_args()

certs = getCerts(args.hostname)

if args.print_chain:
    # Get the "root's" issuer, since it may not be sent because the user
    # already has it.
    certOutput = subprocess.run(
        [
            'openssl',
            'x509',
            '-issuer',
            '-nameopt',
            'multiline,space_eq',
            '-noout'
        ],
        input = certs[0],
        capture_output=True,
        encoding='utf-8'
    ).stdout
    issuerCommonName = get_subject_field(certOutput, 'commonName')
    certCommonName = cn_pin(certs[0])
    if issuerCommonName != certCommonName:
        print(issuerCommonName)
    for cert in certs:
        print(cn_pin(cert))
    exit(0)

class TestType(Enum):
    ALL_VALID = "All Valid"
    ROOT_VALID_LEAF_ZERO = "Root Valid, Leaf Zero"
    ROOT_ZERO_LEAF_VALID = "Root Zero, Leaf Valid"
    ROOT_INVALID_LEAF_INVALID = "Root Invalid, Leaf Invalid"
    ROOT_ONLY_VALID = "Root Only-Valid"
    ROOT_ONLY_INVALID = "Root Only-Invalid"
    LEAF_ONLY_VALID = "Leaf Only-Valid"
    LEAF_ONLY_INVALID = "Leaf Only-Invalid"
    # Determine whether trust-anchor + leaf valid is viable option for Android,
    # this is effectively the same as ROOT_VALID_LEAF_VALID on iOS
    TRUST_ANCHOR_LEAF_VALID = "Trust Anchor, Leaf Valid"
    # Determine whether trust-anchor + leaf invalid produces error on Android,
    # this is effectively the same as ROOT_VALID_LEAF_ZERO on iOS
    TRUST_ANCHOR_LEAF_INVALID = "Trust Anchor, Leaf Invalid"
    # Determine whether trust-anchor + valid leaf + invalid leaf succeeds
    # on Android, turning the pin-set into OR operation
    # On iOS this will map to single valid root + valid leaf + invalid leaf
    TRUST_ANCHOR_MULTIPLE_LEAF = "Root Valid, Multiple Leaves"

def buildTestFiles(testType, hostname, certs):
    def updateXML(hostname, certs, testType, xmlPath, rootPin, leafPins, anchorCert):
        config = ET.Element('network-security-config')
        domainConfig = ET.SubElement(config, 'domain-config')

        domain = ET.SubElement(domainConfig, 'domain', includeSubdomains='false')
        domain.text = hostname

        rawdataPath = os.path.join(os.path.dirname(os.path.dirname(xmlPath)), "raw")

        if anchorCert is not None:
            trustAnchors = ET.SubElement(domainConfig, 'trust-anchors')
            ET.SubElement(trustAnchors, 'certificates', src='@raw/anchor_cert')
            trustAnchorPath = os.path.join(rawdataPath, 'anchor_cert.crt')
            with open(trustAnchorPath, 'w') as f:
                f.write(anchorCert)

        pins = []
        pins.extend(leafPins)
        if rootPin is not None:
            pins.append(rootPin)

        if pins:
            pinSet = ET.SubElement(domainConfig, 'pin-set')
            for pin in pins:
                pinElement = ET.SubElement(pinSet, 'pin', digest='SHA-256')
                pinElement.text = pin

        tree = ET.ElementTree(config)
        ET.indent(tree, space='    ')
        os.makedirs(os.path.dirname(xmlPath), exist_ok=True)
        with open(xmlPath, 'wb') as f:
            tree.write(f, encoding='utf-8', xml_declaration=True)

        # Companion metadata file, written next to the NSC file
        metadata = {'Annotate': testType.value, 'Host': hostname}
        if len(leafPins) == 1:
            metadata['RealLeaf'] = spki_pin(certs[-1])
        if rootPin is not None:
            metadata['RealRoot'] = spki_pin(certs[0])
        if leafPins:
            metadata['TestLeaf'] = leafPins
        if rootPin is not None:
            metadata['TestRoot'] = rootPin

        metadataPath = os.path.join(rawdataPath, ANDROID_METADATA_FILENAME)
        with open(metadataPath, 'w') as f:
            json.dump(metadata, f, indent=4, sort_keys=True)

    def updatePlist(hostname, certs, testType, plistPath, rootPin, leafPins):
        try:
            with open(plistPath, 'rb') as f:
                plist = plistlib.load(f)
        except FileNotFoundError:
            plist = {}

        plist['AppTestValues'] = {'Annotate': testType.value, 'Host': hostname}
        if len(leafPins) == 1:
            plist['AppTestValues']['RealLeaf'] = spki_pin(certs[-1])
        plist['AppTestValues']['TestLeaf'] = leafPins
        if rootPin is not None:
            plist['AppTestValues']['RealRoot'] = spki_pin(certs[0])
            plist['AppTestValues']['TestRoot'] = rootPin

        pinDict = {'NSIncludesSubdomains': False}
        if leafPins:
            pinDict['NSPinnedLeafIdentities'] = [
                {'SPKI-SHA256-BASE64': leafPin} for leafPin in leafPins
            ]
        if rootPin is not None:
            pinDict['NSPinnedCAIdentities'] = [{'SPKI-SHA256-BASE64': rootPin}]

        plist.setdefault('NSAppTransportSecurity', {})['NSPinnedDomains'] = {hostname: pinDict}

        with open(plistPath, 'wb') as f:
            plistlib.dump(plist, f)

    BASE64_ZEROS = 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA='

    def invalidate(pin):
        # Return a pin with its first character case-swapped, breaking the match.
        return pin[0].swapcase() + pin[1:]

    # Each test type maps to a recipe describing how to build its configuration
    # from the available certificates. The recipe uses lambdas so the actual
    # pin computation happens only when the test is built, against real certs.
    TEST_RECIPES = {
        TestType.ALL_VALID: lambda c: (spki_pin(c[0]), [spki_pin(c[-1])], None, "allValid", "AllValid"),
        TestType.ROOT_VALID_LEAF_ZERO: lambda c: (spki_pin(c[0]), [BASE64_ZEROS], None, "leafZero", "LeafZero"),
        TestType.ROOT_ZERO_LEAF_VALID: lambda c: (BASE64_ZEROS, [spki_pin(c[-1])], None, "rootZero", "RootZero"),
        TestType.ROOT_INVALID_LEAF_INVALID: lambda c: (invalidate(spki_pin(c[0])), [invalidate(spki_pin(c[-1]))], None, "allInvalid", "Invalid"),
        TestType.ROOT_ONLY_VALID: lambda c: (spki_pin(c[0]), [], None, "rootPinOnly", "RootOnly"),
        TestType.ROOT_ONLY_INVALID: lambda c: (invalidate(spki_pin(c[0])), [], None, "rootPinOnlyInvalid", "RootOnlyInvalid"),
        TestType.LEAF_ONLY_VALID: lambda c: (None, [spki_pin(c[-1])], None, "leafPinOnly", "LeafOnly"),
        TestType.LEAF_ONLY_INVALID: lambda c: (None, [invalidate(spki_pin(c[-1]))], None, "leafPinOnlyInvalid", "LeafOnlyInvalid"),
        TestType.TRUST_ANCHOR_LEAF_VALID: lambda c: (None, [spki_pin(c[-1])], c[0], "trustAnchorLeafValid", None),
        TestType.TRUST_ANCHOR_LEAF_INVALID: lambda c: (None, [invalidate(spki_pin(c[-1]))], c[0], "trustAnchorLeafInvalid", None),
        TestType.TRUST_ANCHOR_MULTIPLE_LEAF: lambda c: (None, [spki_pin(c[-1]), BASE64_ZEROS], c[0], "trustAnchorLeafMultiple", "RootMultiLeaf"),
    }

    rootPin, leafPins, trustAnchor, androidDir, iOSNamePart = TEST_RECIPES[testType](certs)
    baseDir = os.path.dirname(os.path.abspath(__file__))

    if androidDir is not None:
        xmlPath = os.path.join(baseDir, "Android/app/src", androidDir, "res/xml/network_security_config.xml")
        updateXML(hostname, certs, testType, xmlPath, rootPin, leafPins, trustAnchor)

    if iOSNamePart is not None:
        # iOS bundles trust-anchor into NSPinnedCAIdentities, so when a test
    # has a trust-anchor without a separately-specified root pin, collapse
    # them into the iOS root pin configuration.
        if trustAnchor is not None and rootPin is None:
            rootPin = spki_pin(certs[0])
        plistPath = os.path.join(baseDir, "iOS/Test-TLS-Pinning-" + iOSNamePart + "-Info.plist")
        updatePlist(hostname, certs, testType, plistPath, rootPin, leafPins)

for testType in TestType:
    buildTestFiles(testType, args.hostname, certs)
