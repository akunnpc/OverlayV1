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
        val context = webView.context
        try {
            val wasmCacheDir = java.io.File(context.cacheDir, "WebView/Default/HTTP Cache/Code Cache/wasm")
            if (!wasmCacheDir.exists()) {
                wasmCacheDir.mkdirs()
            }
        } catch (_: Exception) { }

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.setSupportZoom(true)
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mediaPlaybackRequiresUserGesture = false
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
                injectSelectPolyfill(view)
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
                injectSelectPolyfill(view)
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
                if (newProgress > 50) {
                    injectSelectPolyfill(view)
                }
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: android.webkit.JsResult?
            ): Boolean {
                result?.confirm()
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: android.webkit.JsResult?
            ): Boolean {
                result?.confirm()
                return true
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

    private fun injectSelectPolyfill(view: WebView?) {
        val js = """
            (function() {
                if (window.__selectPolyfillInjected) return;
                window.__selectPolyfillInjected = true;

                function escapeHtml(str) {
                    return (str || '').replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
                }

                function showCustomSelectDialog(select) {
                    var oldModal = document.getElementById('native-select-polyfill-modal');
                    if (oldModal) oldModal.remove();

                    var modal = document.createElement('div');
                    modal.id = 'native-select-polyfill-modal';
                    modal.style.cssText = 'position:fixed !important;top:0 !important;left:0 !important;width:100vw !important;height:100vh !important;background:rgba(0,0,0,0.65) !important;z-index:2147483647 !important;display:flex !important;flex-direction:column !important;justify-content:center !important;align-items:center !important;box-sizing:border-box !important;padding:12px !important;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif !important;';

                    var card = document.createElement('div');
                    card.style.cssText = 'background:#ffffff !important;color:#202124 !important;width:100% !important;max-width:320px !important;max-height:80vh !important;border-radius:14px !important;box-shadow:0 8px 32px rgba(0,0,0,0.35) !important;display:flex !important;flex-direction:column !important;overflow:hidden !important;';

                    var header = document.createElement('div');
                    header.style.cssText = 'padding:12px 16px !important;font-size:15px !important;font-weight:600 !important;border-bottom:1px solid #e0e0e0 !important;display:flex !important;justify-content:space-between !important;align-items:center !important;background:#f8f9fa !important;';

                    var titleText = "Select Option";
                    if (select.name) titleText = select.name;
                    if (select.id) {
                        var label = document.querySelector('label[for="' + select.id + '"]');
                        if (label && label.innerText) titleText = label.innerText.trim();
                    }

                    header.innerHTML = '<span style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;margin-right:8px;color:#202124;">' + escapeHtml(titleText) + '</span>' +
                        '<button type="button" id="select-close-btn" style="background:none;border:none;font-size:18px;line-height:1;color:#5f6368;cursor:pointer;padding:4px 8px;">✕</button>';

                    var listContainer = document.createElement('div');
                    listContainer.style.cssText = 'overflow-y:auto !important;padding:4px 0 !important;flex:1 !important;-webkit-overflow-scrolling:touch !important;';

                    var children = Array.from(select.children);
                    var optionIndex = 0;

                    function addOptionItem(opt, idx) {
                        var item = document.createElement('div');
                        var isSelected = opt.selected || select.selectedIndex === idx;

                        item.style.cssText = 'padding:12px 16px !important;font-size:14px !important;cursor:pointer !important;display:flex !important;align-items:center !important;justify-content:space-between !important;background:' + (isSelected ? '#e8f0fe' : 'transparent') + ' !important;color:' + (isSelected ? '#1a73e8' : '#202124') + ' !important;font-weight:' + (isSelected ? '600' : '400') + ' !important;border-bottom:1px solid #f1f3f4 !important;';

                        item.innerHTML = '<span>' + escapeHtml(opt.text || opt.value) + '</span>' +
                            (isSelected ? '<span style="color:#1a73e8;font-weight:bold;margin-left:8px;">✓</span>' : '');

                        item.addEventListener('click', function(e) {
                            e.stopPropagation();
                            e.preventDefault();
                            select.value = opt.value;
                            select.selectedIndex = idx;

                            var changeEvent = new Event('change', { bubbles: true });
                            select.dispatchEvent(changeEvent);

                            var inputEvent = new Event('input', { bubbles: true });
                            select.dispatchEvent(inputEvent);

                            modal.remove();
                        });

                        listContainer.appendChild(item);
                    }

                    children.forEach(function(child) {
                        if (child.tagName.toLowerCase() === 'optgroup') {
                            var groupHeader = document.createElement('div');
                            groupHeader.style.cssText = 'padding:10px 16px 4px 16px !important;font-size:12px !important;font-weight:700 !important;color:#1a73e8 !important;text-transform:uppercase !important;letter-spacing:0.5px !important;background:#f8f9fa !important;';
                            groupHeader.textContent = child.label || 'Group';
                            listContainer.appendChild(groupHeader);

                            Array.from(child.children).forEach(function(opt) {
                                if (opt.tagName.toLowerCase() === 'option') {
                                    addOptionItem(opt, optionIndex++);
                                }
                            });
                        } else if (child.tagName.toLowerCase() === 'option') {
                            addOptionItem(child, optionIndex++);
                        }
                    });

                    card.appendChild(header);
                    card.appendChild(listContainer);
                    modal.appendChild(card);

                    modal.addEventListener('click', function(e) {
                        if (e.target === modal) modal.remove();
                    });

                    document.body.appendChild(modal);

                    var closeBtn = document.getElementById('select-close-btn');
                    if (closeBtn) {
                        closeBtn.addEventListener('click', function(e) {
                            e.stopPropagation();
                            modal.remove();
                        });
                    }
                }

                function handleSelectTrigger(e) {
                    var select = e.target.closest('select');
                    if (select && !select.disabled) {
                        e.preventDefault();
                        e.stopPropagation();
                        if (typeof select.blur === 'function') select.blur();
                        showCustomSelectDialog(select);
                    }
                }

                document.addEventListener('touchstart', handleSelectTrigger, { capture: true, passive: false });
                document.addEventListener('mousedown', handleSelectTrigger, { capture: true });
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
