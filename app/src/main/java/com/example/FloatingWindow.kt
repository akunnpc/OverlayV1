package com.example

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.provider.Settings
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

    // Inactivity Handler for auto-minimizing
    private val inactivityHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val autoMinimizeRunnable = Runnable {
        if (isPanelVisible) {
            minimizePanel()
        }
    }
    private val INACTIVITY_TIMEOUT_MS = 10000L // 10 seconds

    private lateinit var webViewManager: WebViewManager

    // UI elements in Panel
    private val panelRoot: com.google.android.material.card.MaterialCardView = panelView.findViewById(R.id.panelRoot)
    private val statusIndicator: View = panelView.findViewById(R.id.statusIndicator)
    private val vStatusDot: View = panelView.findViewById(R.id.vStatusDot)
    private val tvStatusText: TextView = panelView.findViewById(R.id.tvStatusText)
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
        val displayMetrics = context.resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val screenHeight = displayMetrics.heightPixels

        val defaultWidthPx = (300 * density).toInt()
        val defaultHeightPx = (250 * density).toInt()

        val initialWidth = minOf(defaultWidthPx, (screenWidth * 0.65f).toInt())
        val initialHeight = minOf(defaultHeightPx, (screenHeight * 0.70f).toInt())

        layoutParamsPanel = WindowManager.LayoutParams(
            initialWidth,
            initialHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (20 * density).toInt()
            y = (20 * density).toInt()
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
                resetInactivityTimer()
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
                        val displayMetrics = context.resources.displayMetrics
                        val maxX = displayMetrics.widthPixels - layoutParamsPanel.width
                        val maxY = displayMetrics.heightPixels - layoutParamsPanel.height
                        layoutParamsPanel.x = (initialX + deltaX).coerceIn(0, maxOf(0, maxX))
                        layoutParamsPanel.y = (initialY + deltaY).coerceIn(0, maxOf(0, maxY))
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
            private val minWidthPx = (180 * displayMetrics.density).toInt()
            private val minHeightPx = (150 * displayMetrics.density).toInt()
            private val maxWidthPx = displayMetrics.widthPixels
            private val maxHeightPx = displayMetrics.heightPixels

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                resetInactivityTimer()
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
        statusIndicator.setOnClickListener {
            resetInactivityTimer()
            if (isWindowFocused()) {
                if (etAddress.hasFocus()) {
                    etAddress.clearFocus()
                    hideKeyboard(etAddress)
                }
                disableWindowFocus()
            } else {
                enableWindowFocus()
            }
        }

        btnPin.setOnClickListener {
            resetInactivityTimer()
            isPinned = !isPinned
            if (isPinned) {
                stopInactivityTimer()
                btnPin.setColorFilter(Color.parseColor("#A8EFFE"))
                btnResizeHandle.visibility = View.GONE
            } else {
                btnPin.setColorFilter(Color.parseColor("#CAC4D0"))
                btnResizeHandle.visibility = View.VISIBLE
                resetInactivityTimer()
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
            resetInactivityTimer()
            if (opacityBarContainer.visibility == View.VISIBLE) {
                opacityBarContainer.visibility = View.GONE
            } else {
                opacityBarContainer.visibility = View.VISIBLE
            }
        }

        btnAdBlock.setOnClickListener {
            resetInactivityTimer()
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
                resetInactivityTimer()
                val clampedProgress = maxOf(20, progress) // min 20% visible
                val alphaValue = clampedProgress / 100f
                panelView.alpha = alphaValue
                tvOpacityValue.text = "$clampedProgress%"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) { resetInactivityTimer() }
            override fun onStopTrackingTouch(seekBar: SeekBar?) { resetInactivityTimer() }
        })

        // --- Web Toolbar Buttons ---
        btnBack.setOnClickListener { resetInactivityTimer(); webViewManager.goBack() }
        btnForward.setOnClickListener { resetInactivityTimer(); webViewManager.goForward() }
        btnRefresh.setOnClickListener { resetInactivityTimer(); webViewManager.refresh() }
        btnHome.setOnClickListener { resetInactivityTimer(); webViewManager.loadDefaultUrl() }
        btnGoogle.setOnClickListener { resetInactivityTimer(); webViewManager.loadGoogle() }
        btnChunkbase.setOnClickListener { resetInactivityTimer(); webViewManager.loadChunkbase() }

        // --- Address Bar Focus & Action Listeners ---
        etAddress.setOnTouchListener { v, event ->
            resetInactivityTimer()
            if (event.action == MotionEvent.ACTION_UP) {
                enableWindowFocus()
                v.requestFocus()
                showKeyboard(v)
            }
            false
        }

        etAddress.setOnClickListener {
            resetInactivityTimer()
            enableWindowFocus()
            etAddress.requestFocus()
            showKeyboard(etAddress)
        }

        etAddress.setOnEditorActionListener { _, actionId, _ ->
            resetInactivityTimer()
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
            resetInactivityTimer()
            if (hasFocus) {
                enableWindowFocus()
                showKeyboard(view)
            } else {
                hideKeyboard(view)
                disableWindowFocus()
            }
        }

        webView.setOnTouchListener { _, event ->
            resetInactivityTimer()
            if (event.action == MotionEvent.ACTION_DOWN) {
                if (etAddress.hasFocus()) {
                    etAddress.clearFocus()
                    hideKeyboard(etAddress)
                }
                disableWindowFocus()
            }
            false
        }
    }

    private fun isWindowFocused(): Boolean {
        return (layoutParamsPanel.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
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
        updateActiveIndicator(true)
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
        updateActiveIndicator(false)
    }

    private fun updateActiveIndicator(isActive: Boolean) {
        val density = context.resources.displayMetrics.density
        if (isActive) {
            panelRoot.strokeColor = Color.parseColor("#00E676")
            panelRoot.strokeWidth = (2.5f * density).toInt()
            statusIndicator.setBackgroundResource(R.drawable.bg_status_indicator_active)
            vStatusDot.setBackgroundResource(R.drawable.ic_dot_active)
            tvStatusText.text = "ACTIVE FOCUS"
            tvStatusText.setTextColor(Color.parseColor("#00E676"))
        } else {
            panelRoot.strokeColor = Color.parseColor("#3F3F46")
            panelRoot.strokeWidth = (1.5f * density).toInt()
            statusIndicator.setBackgroundResource(R.drawable.bg_status_indicator_inactive)
            vStatusDot.setBackgroundResource(R.drawable.ic_dot_inactive)
            tvStatusText.text = "PASS-THROUGH"
            tvStatusText.setTextColor(Color.parseColor("#A1A1AA"))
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

    private fun resetInactivityTimer() {
        inactivityHandler.removeCallbacks(autoMinimizeRunnable)
        if (isPanelVisible && !isPinned) {
            inactivityHandler.postDelayed(autoMinimizeRunnable, INACTIVITY_TIMEOUT_MS)
        }
    }

    private fun stopInactivityTimer() {
        inactivityHandler.removeCallbacks(autoMinimizeRunnable)
    }

    fun showBubble() {
        stopInactivityTimer()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            return
        }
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
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            return
        }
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
        disableWindowFocus()
        webViewManager.resume()

        if (isBubbleAdded) {
            bubbleView.visibility = View.GONE
        }
        resetInactivityTimer()
    }

    fun minimizePanel() {
        stopInactivityTimer()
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
        stopInactivityTimer()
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
