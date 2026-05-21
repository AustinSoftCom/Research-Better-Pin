// Copyright (c) 2026 AustinSoft.com

package com.austinsoft.test_tls_pinning

data class TlsConfig(
    val testType: String,
    val host: String,
    val expectedLeafPin: String?,
    val expectedRootPin: String?,
    val leafPin: String?,
    val rootPin: String?,
)
