package com.example

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.util.Patterns
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ProgressBar
import java.io.ByteArrayInputStream
import java.net.URLEncoder

class WebViewManager(
    private val webView: WebView,
    private val progressBar: ProgressBar,
    private val addressBar: EditText
) {

    val chunkbaseUrl: String = "https://www.chunkbase.com/apps/seed-map"
    val googleUrl: String = "https://www.google.com"

    var isAdBlockEnabled: Boolean = true
        private set

    private val adDomains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "amazon-adsystem.com",
        "adnxs.com",
        "criteo.com",
        "outbrain.com",
        "taboola.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "adform.net",
        "mediavine.com",
        "ezoic.net",
        "buysellads.com",
        "popads.net",
        "scorecardresearch.com",
        "quantserve.com",
        "exoclick.com",
        "propellerads.com",
        "monetag.com"
    )

    private val adKeywords = listOf(
        "/googleads",
        "pagead2.googlesyndication",
        "/pagead/",
        "show_ads.js",
        "adsbygoogle",
        "/adsystem/",
        "/ad-server",
        "/adserver",
        "ad_frame",
        "sponsor_banner",
        "popunder",
        "popup_ad"
    )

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
                if (isAdBlockEnabled) {
                    injectAdBlockCss(view)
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
                if (isAdBlockEnabled) {
                    injectAdBlockCss(view)
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (isAdBlockEnabled && request != null) {
                    val url = request.url.toString().lowercase()
                    if (isAdUrl(url)) {
                        return WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }
                }
                return super.shouldInterceptRequest(view, request)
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

    private fun isAdUrl(url: String): Boolean {
        val host = try { Uri.parse(url).host?.lowercase() ?: "" } catch (e: Exception) { "" }
        if (host.isNotEmpty()) {
            for (domain in adDomains) {
                if (host == domain || host.endsWith(".$domain")) {
                    return true
                }
            }
        }
        for (keyword in adKeywords) {
            if (url.contains(keyword)) {
                return true
            }
        }
        return false
    }

    private fun injectAdBlockCss(view: WebView?) {
        val js = """
            (function() {
                var css = 'ins.adsbygoogle, .adsbygoogle, [id*="google_ads"], iframe[src*="googleads"], iframe[id*="google_ads"], [class*="ad-slot"], [class*="ad_slot"], [id*="ad-slot"], [id*="ad_slot"], .chunkbase-ad, .ad-container, .ad-wrapper, [class*="ezoic"], [id*="ezoic"], [class*="mediavine"], [id*="mediavine"], [id*="taboola"], [id*="outbrain"], div[id^="dfp-"], div[id^="div-gpt-ad"] { display: none !important; visibility: hidden !important; height: 0 !important; width: 0 !important; opacity: 0 !important; pointer-events: none !important; }';
                var head = document.head || document.getElementsByTagName('head')[0];
                if (head) {
                    var style = document.createElement('style');
                    style.type = 'text/css';
                    style.appendChild(document.createTextNode(css));
                    head.appendChild(style);
                }
                function removeAds() {
                    var selectors = [
                        'ins.adsbygoogle', 'iframe[src*="googleads"]', 'iframe[src*="doubleclick"]',
                        'div[id*="ezoic"]', 'div[class*="ezoic"]', 'div[class*="mediavine"]',
                        'div[id*="google_ads"]', '[class*="ad-container"]', '[class*="ad-box"]'
                    ];
                    selectors.forEach(function(s) {
                        var els = document.querySelectorAll(s);
                        for (var i = 0; i < els.length; i++) {
                            els[i].style.display = 'none';
                        }
                    });
                }
                removeAds();
                setTimeout(removeAds, 1000);
                setTimeout(removeAds, 2500);
            })();
        """.trimIndent()
        view?.evaluateJavascript(js, null)
    }

    fun toggleAdBlock(): Boolean {
        isAdBlockEnabled = !isAdBlockEnabled
        refresh()
        return isAdBlockEnabled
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
