// Copyright (c) 2026 AustinSoft.com

package com.austinsoft.test_tls_pinning

import android.content.Context
import org.json.JSONObject

object TlsConfigParser {

    fun parse(context: Context): TlsConfig {
        val json = context.resources.openRawResource(R.raw.test_metadata)
            .bufferedReader()
            .use { it.readText() }
        val obj = JSONObject(json)

        val testLeaf = if (obj.has("TestLeaf")) {
            obj.getJSONArray("TestLeaf").optString(0).ifEmpty { null }
        } else null

        return TlsConfig(
            testType = obj.getString("Annotate"),
            host = obj.getString("Host"),
            expectedLeafPin = obj.optString("RealLeaf").ifEmpty { null },
            expectedRootPin = obj.optString("RealRoot").ifEmpty { null },
            leafPin = testLeaf,
            rootPin = obj.optString("TestRoot").ifEmpty { null },
        )
    }
}
