// Copyright (c) 2026 AustinSoft.com

package com.austinsoft.test_tls_pinning

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.color.MaterialColors
import com.austinsoft.test_tls_pinning.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var viewModel: TlsPinningViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setSupportActionBar(binding.toolbar)

        viewModel = ViewModelProvider(
            this,
            TlsPinningViewModel.Factory(applicationContext),
        )[TlsPinningViewModel::class.java]

        supportActionBar?.title = viewModel.config.testType

        bindConfig()
        observeState()

        binding.testButton.setOnClickListener { viewModel.runTest() }
    }

    private fun bindConfig() {
        val config = viewModel.config

        binding.valueHost.text = config.host

        val leafPresent = config.expectedLeafPin != null
        binding.groupExpectedLeaf.visibility = if (leafPresent) View.VISIBLE else View.GONE
        binding.groupLeafPin.visibility = if (leafPresent) View.VISIBLE else View.GONE
        if (leafPresent) {
            binding.valueExpectedLeaf.text = config.expectedLeafPin
            setPinText(binding.valueLeafPin, config.leafPin, config.expectedLeafPin)
        }

        val rootPresent = config.expectedRootPin != null
        binding.groupExpectedRoot.visibility = if (rootPresent) View.VISIBLE else View.GONE
        binding.groupRootPin.visibility = if (rootPresent) View.VISIBLE else View.GONE
        if (rootPresent) {
            binding.valueExpectedRoot.text = config.expectedRootPin
            setPinText(binding.valueRootPin, config.rootPin, config.expectedRootPin)
        }
    }

    private fun setPinText(view: TextView, pin: String?, expected: String?) {
        view.text = pin ?: getString(R.string.pin_not_configured)
        val matches = (pin == expected)
        view.setTextColor(
            if (matches) {
                MaterialColors.getColor(view, com.google.android.material.R.attr.colorOnSurface)
            } else {
                MaterialColors.getColor(view, com.google.android.material.R.attr.colorError)
            }
        )
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.isButtonEnabled.collect { enabled ->
                        binding.testButton.isEnabled = enabled
                    }
                }
                launch {
                    viewModel.result.collect { result -> showResult(result) }
                }
            }
        }
    }

    private fun showResult(result: TestResult?) {
        when (result) {
            null -> {
                binding.resultPlaceholder.visibility = View.VISIBLE
                binding.resultError.visibility = View.GONE
                binding.resultWebView.visibility = View.GONE
            }
            is TestResult.Error -> {
                binding.resultPlaceholder.visibility = View.GONE
                binding.resultError.visibility = View.VISIBLE
                binding.resultWebView.visibility = View.GONE
                binding.resultError.text = result.message
            }
            is TestResult.Html -> {
                binding.resultPlaceholder.visibility = View.GONE
                binding.resultError.visibility = View.GONE
                binding.resultWebView.visibility = View.VISIBLE
                binding.resultWebView.loadDataWithBaseURL(
                    "https://${viewModel.config.host}",
                    result.content,
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
        }
    }
}
