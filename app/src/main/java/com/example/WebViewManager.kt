package com.example

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.util.Patterns
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ProgressBar
import java.net.URLEncoder

class WebViewManager(
    private val webView: WebView,
    private val progressBar: ProgressBar,
    private val addressBar: EditText
) {

    val chunkbaseUrl: String = "https://www.chunkbase.com/apps/seed-map"
    val googleUrl: String = "https://www.google.com"

    init {
        setupWebViewSettings()
        setupClients()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebViewSettings() {
        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.setSupportZoom(true)
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

        // Custom User Agent to ensure full desktop/mobile web responsiveness
        val defaultUserAgent = settings.userAgentString
        settings.userAgentString = "$defaultUserAgent ChunkOverlay/1.0"
    }

    private fun setupClients() {
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                progressBar.visibility = View.VISIBLE
                url?.let {
                    if (!addressBar.hasFocus()) {
                        addressBar.setText(it)
                    }
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                progressBar.visibility = View.GONE
                url?.let {
                    if (!addressBar.hasFocus()) {
                        addressBar.setText(it)
                    }
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return false // Allow webview to handle all links internally
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                if (newProgress < 100) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                }
            }
        }
    }

    fun loadDefaultUrl() {
        loadChunkbase()
    }

    fun loadGoogle() {
        loadUrl(googleUrl)
    }

    fun loadChunkbase() {
        loadUrl(chunkbaseUrl)
    }

    /**
     * Loads a given input string into the WebView.
     * Smartly detects whether the input is a direct URL or a search query.
     */
    fun loadUrl(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return

        val targetUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            Patterns.WEB_URL.matcher(trimmed).matches() || (trimmed.contains(".") && !trimmed.contains(" ")) -> {
                "https://$trimmed"
            }
            else -> {
                val encodedQuery = URLEncoder.encode(trimmed, "UTF-8")
                "https://www.google.com/search?q=$encodedQuery"
            }
        }

        webView.loadUrl(targetUrl)
    }

    fun goBack(): Boolean {
        return if (webView.canGoBack()) {
            webView.goBack()
            true
        } else {
            false
        }
    }

    fun goForward(): Boolean {
        return if (webView.canGoForward()) {
            webView.goForward()
            true
        } else {
            false
        }
    }

    fun refresh() {
        webView.reload()
    }

    /**
     * Pause JavaScript execution, timers, and rendering to reduce CPU/RAM usage when minimized/hidden.
     */
    fun pause() {
        webView.onPause()
        webView.pauseTimers()
    }

    /**
     * Resume JavaScript execution, timers, and rendering when overlay is visible again.
     */
    fun resume() {
        webView.onResume()
        webView.resumeTimers()
    }

    fun destroy() {
        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.clearHistory()
        webView.removeAllViews()
        webView.destroy()
    }
}
