// Copyright (c) 2026 AustinSoft.com

package com.austinsoft.test_tls_pinning

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TlsPinningViewModel(context: Context) : ViewModel() {

    val config: TlsConfig = TlsConfigParser.parse(context)

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _result = MutableStateFlow<TestResult?>(null)
    val result: StateFlow<TestResult?> = _result.asStateFlow()

    /** Button is enabled when at least one pin is configured and no test is running. */
    val isButtonEnabled: StateFlow<Boolean> = _isRunning
        .map { running -> !running && (config.leafPin != null || config.rootPin != null) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = !_isRunning.value && (config.leafPin != null || config.rootPin != null),
        )

    fun runTest() {
        if (_isRunning.value) return
        _isRunning.value = true
        _result.value = null

        viewModelScope.launch {
            val output = withContext(Dispatchers.IO) { TlsTestManager.runTest(config) }
            _result.value = output
            _isRunning.value = false
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            TlsPinningViewModel(context.applicationContext) as T
    }
}
