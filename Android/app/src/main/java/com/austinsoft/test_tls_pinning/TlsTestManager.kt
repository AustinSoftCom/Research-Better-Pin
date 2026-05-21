// Copyright (c) 2026 AustinSoft.com

package com.austinsoft.test_tls_pinning

import android.util.Base64
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

object TlsTestManager {

    fun runTest(config: TlsConfig): TestResult {
        val chainRef = AtomicReference<Array<X509Certificate>?>(null)
        val defaultTm = defaultTrustManager()

        val pinningTm = object : X509TrustManager {
            override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm.acceptedIssuers

            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                defaultTm.checkClientTrusted(chain, authType)

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                // Validate the chain against the system trust store first.
                defaultTm.checkServerTrusted(chain, authType)

                // Capture the chain so we can report actual pins even on mismatch.
                chainRef.set(chain)

                // Check configured pins.
                if (config.leafPin != null) {
                    val actual = computePin(chain.first())
                    if (actual != config.leafPin) {
                        throw SSLPeerUnverifiedException(
                            "Leaf certificate pin mismatch.\nExpected: ${config.leafPin}\nActual:   $actual"
                        )
                    }
                }
                if (config.rootPin != null) {
                    val actual = computePin(chain.last())
                    if (actual != config.rootPin) {
                        throw SSLPeerUnverifiedException(
                            "Root certificate pin mismatch.\nExpected: ${config.rootPin}\nActual:   $actual"
                        )
                    }
                }
            }
        }

        return try {
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf(pinningTm), null)

            val conn = URL("https://${config.host}").openConnection() as HttpsURLConnection
            conn.sslSocketFactory = sslContext.socketFactory
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.connect()

            val html = conn.inputStream.bufferedReader().readText()
            conn.disconnect()

            TestResult.Html(html)
        } catch (e: Exception) {
            TestResult.Error(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Returns the base64-encoded SHA-256 hash of the certificate's SubjectPublicKeyInfo. */
    fun computePin(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded)
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    private fun defaultTrustManager(): X509TrustManager {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null as KeyStore?)
        return tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
    }
}
