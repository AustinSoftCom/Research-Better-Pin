// Copyright (c) 2026 AustinSoft.com

package com.austinsoft.test_tls_pinning

sealed class TestResult {
    data class Error(val message: String) : TestResult()
    data class Html(val content: String) : TestResult()
}
