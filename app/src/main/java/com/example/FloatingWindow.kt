package com.example

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.webkit.WebView
import androidx.appcompat.view.ContextThemeWrapper
import kotlin.math.abs

class FloatingWindow(private val context: Context) {

    private val themedContext: Context = ContextThemeWrapper(context, R.style.Theme_ChunkOverlay)

    private val windowManager: WindowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val bubbleView: View =
        LayoutInflater.from(themedContext).inflate(R.layout.overlay_bubble, null)
    private val panelView: View =
        LayoutInflater.from(themedContext).inflate(R.layout.overlay_panel, null)

    private lateinit var layoutParamsBubble: WindowManager.LayoutParams
    private lateinit var layoutParamsPanel: WindowManager.LayoutParams

    private var isBubbleAdded = false
    private var isPanelAdded = false
    private var isPanelVisible = false
    private var isPinned = false

    private lateinit var webViewManager: WebViewManager

    // UI elements in Panel
    private val headerBar: View = panelView.findViewById(R.id.headerBar)
    private val btnClose: ImageView = panelView.findViewById(R.id.btnClose)
    private val btnMinimize: ImageView = panelView.findViewById(R.id.btnMinimize)
    private val btnPin: ImageView = panelView.findViewById(R.id.btnPin)
    private val btnOpacityToggle: ImageView = panelView.findViewById(R.id.btnOpacityToggle)
    private val btnAdBlock: ImageView = panelView.findViewById(R.id.btnAdBlock)
    private val opacityBarContainer: LinearLayout = panelView.findViewById(R.id.opacityBarContainer)
    private val seekBarOpacity: SeekBar = panelView.findViewById(R.id.seekBarOpacity)
    private val tvOpacityValue: TextView = panelView.findViewById(R.id.tvOpacityValue)

    private val btnBack: ImageView = panelView.findViewById(R.id.btnBack)
    private val btnForward: ImageView = panelView.findViewById(R.id.btnForward)
    private val btnRefresh: ImageView = panelView.findViewById(R.id.btnRefresh)
    private val btnHome: ImageView = panelView.findViewById(R.id.btnHome)
    private val btnGoogle: ImageView = panelView.findViewById(R.id.btnGoogle)
    private val btnChunkbase: ImageView = panelView.findViewById(R.id.btnChunkbase)
    private val etAddress: EditText = panelView.findViewById(R.id.etAddress)
    private val webView: WebView = panelView.findViewById(R.id.webView)
    private val progressBar: ProgressBar = panelView.findViewById(R.id.progressBar)
    private val btnResizeHandle: ImageView = panelView.findViewById(R.id.btnResizeHandle)

    init {
        bubbleView.clipToOutline = true
        panelView.clipToOutline = true
        setupLayoutParams()
        setupWebView()
        setupListeners()
    }

    private fun setupLayoutParams() {
        val density = context.resources.displayMetrics.density
        val bubbleSize = (48 * density).toInt()

        // Layout params for floating bubble
        layoutParamsBubble = WindowManager.LayoutParams(
            bubbleSize,
            bubbleSize,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 200
        }

        // Layout params for floating window panel
        val initialWidth = (340 * density).toInt()
        val initialHeight = (480 * density).toInt()

        layoutParamsPanel = WindowManager.LayoutParams(
            initialWidth,
            initialHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 80
            y = 150
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        }
    }

    private fun setupWebView() {
        webViewManager = WebViewManager(webView, progressBar, etAddress)
        webViewManager.loadDefaultUrl()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupListeners() {
        // --- Floating Bubble Drag & Click Touch Listener ---
        bubbleView.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = layoutParamsBubble.x
                        initialY = layoutParamsBubble.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = (event.rawX - initialTouchX).toInt()
                        val deltaY = (event.rawY - initialTouchY).toInt()
                        layoutParamsBubble.x = initialX + deltaX
                        layoutParamsBubble.y = initialY + deltaY
                        if (isBubbleAdded) {
                            try {
                                windowManager.updateViewLayout(bubbleView, layoutParamsBubble)
                            } catch (_: Exception) {}
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        val deltaX = abs(event.rawX - initialTouchX)
                        val deltaY = abs(event.rawY - initialTouchY)
                        val clickThreshold = 10 * context.resources.displayMetrics.density
                        if (deltaX < clickThreshold && deltaY < clickThreshold) {
                            // Single tap: Show panel and hide bubble
                            showPanel()
                        }
                        return true
                    }
                }
                return false
            }
        })

        // --- Panel Header Bar Drag Touch Listener ---
        headerBar.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                if (event.action == MotionEvent.ACTION_DOWN) {
                    if (etAddress.hasFocus()) {
                        etAddress.clearFocus()
                        hideKeyboard(etAddress)
                    }
                    disableWindowFocus()
                }

                if (isPinned) return false

                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = layoutParamsPanel.x
                        initialY = layoutParamsPanel.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = (event.rawX - initialTouchX).toInt()
                        val deltaY = (event.rawY - initialTouchY).toInt()
                        layoutParamsPanel.x = initialX + deltaX
                        layoutParamsPanel.y = initialY + deltaY
                        if (isPanelAdded) {
                            try {
                                windowManager.updateViewLayout(panelView, layoutParamsPanel)
                            } catch (_: Exception) {}
                        }
                        return true
                    }
                }
                return false
            }
        })

        // --- Panel Resize Handle Touch Listener ---
        btnResizeHandle.setOnTouchListener(object : View.OnTouchListener {
            private var initialWidth = 0
            private var initialHeight = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private val displayMetrics = context.resources.displayMetrics
            private val minWidthPx = (240 * displayMetrics.density).toInt()
            private val minHeightPx = (200 * displayMetrics.density).toInt()
            private val maxWidthPx = displayMetrics.widthPixels
            private val maxHeightPx = displayMetrics.heightPixels

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                if (isPinned) return false

                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialWidth = layoutParamsPanel.width
                        initialHeight = layoutParamsPanel.height
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = (event.rawX - initialTouchX).toInt()
                        val deltaY = (event.rawY - initialTouchY).toInt()
                        val newWidth = (initialWidth + deltaX).coerceIn(minWidthPx, maxWidthPx)
                        val newHeight = (initialHeight + deltaY).coerceIn(minHeightPx, maxHeightPx)
                        layoutParamsPanel.width = newWidth
                        layoutParamsPanel.height = newHeight
                        if (isPanelAdded) {
                            try {
                                windowManager.updateViewLayout(panelView, layoutParamsPanel)
                            } catch (_: Exception) {}
                        }
                        return true
                    }
                }
                return false
            }
        })

        // --- Window Header Buttons ---
        btnPin.setOnClickListener {
            isPinned = !isPinned
            if (isPinned) {
                btnPin.setColorFilter(Color.parseColor("#A8EFFE"))
                btnResizeHandle.visibility = View.GONE
            } else {
                btnPin.setColorFilter(Color.parseColor("#CAC4D0"))
                btnResizeHandle.visibility = View.VISIBLE
            }
        }

        btnMinimize.setOnClickListener {
            minimizePanel()
        }

        btnClose.setOnClickListener {
            removeOverlay()
            val intent = Intent(context, OverlayService::class.java)
            context.stopService(intent)
        }

        btnOpacityToggle.setOnClickListener {
            if (opacityBarContainer.visibility == View.VISIBLE) {
                opacityBarContainer.visibility = View.GONE
            } else {
                opacityBarContainer.visibility = View.VISIBLE
            }
        }

        btnAdBlock.setOnClickListener {
            val isEnabled = webViewManager.toggleAdBlock()
            if (isEnabled) {
                btnAdBlock.setColorFilter(Color.parseColor("#80DFEA"))
                btnAdBlock.alpha = 1.0f
            } else {
                btnAdBlock.setColorFilter(Color.parseColor("#938F99"))
                btnAdBlock.alpha = 0.5f
            }
        }

        // --- Opacity Slider ---
        seekBarOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val clampedProgress = maxOf(20, progress) // min 20% visible
                val alphaValue = clampedProgress / 100f
                panelView.alpha = alphaValue
                tvOpacityValue.text = "$clampedProgress%"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // --- Web Toolbar Buttons ---
        btnBack.setOnClickListener { webViewManager.goBack() }
        btnForward.setOnClickListener { webViewManager.goForward() }
        btnRefresh.setOnClickListener { webViewManager.refresh() }
        btnHome.setOnClickListener { webViewManager.loadDefaultUrl() }
        btnGoogle.setOnClickListener { webViewManager.loadGoogle() }
        btnChunkbase.setOnClickListener { webViewManager.loadChunkbase() }

        // --- Address Bar Focus & Action Listeners ---
        etAddress.setOnTouchListener { v, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                enableWindowFocus()
                v.requestFocus()
                showKeyboard(v)
            }
            false
        }

        etAddress.setOnClickListener {
            enableWindowFocus()
            etAddress.requestFocus()
            showKeyboard(etAddress)
        }

        etAddress.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEARCH) {
                val url = etAddress.text.toString()
                webViewManager.loadUrl(url)
                hideKeyboard(etAddress)
                etAddress.clearFocus()
                panelView.postDelayed({ disableWindowFocus() }, 150)
                true
            } else {
                false
            }
        }

        etAddress.setOnFocusChangeListener { view, hasFocus ->
            if (hasFocus) {
                enableWindowFocus()
                showKeyboard(view)
            } else {
                hideKeyboard(view)
            }
        }

        webView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                if (etAddress.hasFocus()) {
                    etAddress.clearFocus()
                    hideKeyboard(etAddress)
                }
                enableWindowFocus()
                webView.requestFocus()
            }
            false
        }
    }

    private fun enableWindowFocus() {
        if ((layoutParamsPanel.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0) {
            layoutParamsPanel.flags = layoutParamsPanel.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            if (isPanelAdded) {
                try {
                    windowManager.updateViewLayout(panelView, layoutParamsPanel)
                } catch (_: Exception) {}
            }
        }
    }

    private fun disableWindowFocus() {
        if ((layoutParamsPanel.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0) {
            layoutParamsPanel.flags = layoutParamsPanel.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            if (isPanelAdded) {
                try {
                    windowManager.updateViewLayout(panelView, layoutParamsPanel)
                } catch (_: Exception) {}
            }
        }
    }

    private fun showKeyboard(view: View) {
        view.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard(view: View) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    fun showBubble() {
        if (!isBubbleAdded) {
            try {
                windowManager.addView(bubbleView, layoutParamsBubble)
                isBubbleAdded = true
            } catch (_: Exception) {
                isBubbleAdded = false
            }
        } else {
            bubbleView.visibility = View.VISIBLE
        }

        if (isPanelAdded) {
            panelView.visibility = View.GONE
            isPanelVisible = false
            webViewManager.pause()
        }
    }

    fun showPanel() {
        if (!isPanelAdded) {
            try {
                windowManager.addView(panelView, layoutParamsPanel)
                isPanelAdded = true
            } catch (_: Exception) {
                isPanelAdded = false
            }
        } else {
            panelView.visibility = View.VISIBLE
        }
        isPanelVisible = true
        webViewManager.resume()

        if (isBubbleAdded) {
            bubbleView.visibility = View.GONE
        }
    }

    fun minimizePanel() {
        if (etAddress.hasFocus()) {
            etAddress.clearFocus()
            hideKeyboard(etAddress)
        }
        disableWindowFocus()

        if (isPanelAdded) {
            panelView.visibility = View.GONE
            isPanelVisible = false
            webViewManager.pause()
        }
        if (isBubbleAdded) {
            bubbleView.visibility = View.VISIBLE
        } else {
            showBubble()
        }
    }

    fun removeOverlay() {
        if (etAddress.hasFocus()) {
            etAddress.clearFocus()
            hideKeyboard(etAddress)
        }
        disableWindowFocus()

        if (isBubbleAdded) {
            try {
                windowManager.removeView(bubbleView)
            } catch (_: Exception) {}
            isBubbleAdded = false
        }
        if (isPanelAdded) {
            try {
                windowManager.removeView(panelView)
            } catch (_: Exception) {}
            isPanelAdded = false
        }
        webViewManager.destroy()
    }
}
