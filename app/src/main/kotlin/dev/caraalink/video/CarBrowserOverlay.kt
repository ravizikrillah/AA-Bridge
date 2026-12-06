package dev.caraalink.video

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.caraalink.R
import org.json.JSONObject

/**
 * Fullscreen in-car WebView browser overlay for [AaCarPresentation].
 *
 * Designed for car head units where the OS IME cannot attach to a secondary
 * [android.app.Presentation] window: includes a compact top bar (Back, Reload,
 * YouTube shortcut, Keyboard toggle, Minimize) and a built-in QWERTY virtual
 * keyboard that auto-opens when an input field gains focus.
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class CarBrowserOverlay(
    context: Context,
    private val onMinimize: () -> Unit,
) : FrameLayout(context) {

    private val webView: WebView
    private val contentColumn: LinearLayout
    private val keyboardPanel: LinearLayout
    private var fullscreenContainer: FrameLayout? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var loadedOnce = false
    private var numericMode = false
    private var shiftOn = false

    init {
        setBackgroundColor(Color.parseColor("#0A0E12"))
        isClickable = true
        isFocusable = true

        contentColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        contentColumn.addView(buildTopBar(), LinearLayout.LayoutParams(MATCH_PARENT, dp(44)))

        webView = WebView(context).apply {
            setBackgroundColor(Color.parseColor("#0A0E12"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            val wv = this
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(wv, true)
            }
            addJavascriptInterface(object {
                @JavascriptInterface
                fun onInputFocused() {
                    post { showKeyboard() }
                }
            }, "AaBrowserBridge")

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val scheme = request.url.scheme?.lowercase() ?: return true
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    injectFocusHook()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = callback
                    fullscreenContainer?.let { removeView(it) }
                    val holder = FrameLayout(context).apply {
                        setBackgroundColor(Color.BLACK)
                        addView(view, LayoutParams(MATCH_PARENT, MATCH_PARENT))
                    }
                    fullscreenContainer = holder
                    addView(holder, LayoutParams(MATCH_PARENT, MATCH_PARENT))
                }

                override fun onHideCustomView() {
                    fullscreenContainer?.let { removeView(it) }
                    fullscreenContainer = null
                    customViewCallback = null
                }
            }
        }

        contentColumn.addView(webView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        keyboardPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#11171D"))
            setPadding(dp(6), dp(6), dp(6), dp(6))
            visibility = View.GONE
        }
        rebuildKeyboard()
        contentColumn.addView(keyboardPanel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        addView(contentColumn, LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    fun show(url: String = YOUTUBE_URL) {
        visibility = View.VISIBLE
        bringToFront()
        if (!loadedOnce) {
            loadedOnce = true
            webView.loadUrl(url)
        }
        webView.onResume()
    }

    fun hide() {
        hideKeyboard()
        visibility = View.GONE
    }

    fun destroy() {
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        webView.stopLoading()
        webView.destroy()
    }

    private fun buildTopBar(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(Color.parseColor("#121A20"))
        setPadding(dp(8), dp(4), dp(8), dp(4))

        addView(barButton("←", Color.parseColor("#1B262F"), Color.WHITE) {
            if (webView.canGoBack()) webView.goBack()
        })
        addView(barButton("⟳", Color.parseColor("#1B262F"), Color.WHITE) {
            webView.reload()
        }, marginStart(6))
        addView(barButton("▶ YouTube", Color.parseColor("#CC181E"), Color.WHITE) {
            loadedOnce = true
            webView.loadUrl(YOUTUBE_URL)
        }, marginStart(8))

        addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))

        addView(barButton("⌨", Color.parseColor("#1B262F"), Color.WHITE) {
            if (keyboardPanel.visibility == View.VISIBLE) hideKeyboard() else showKeyboard()
        })
        addView(barButton("Minimize  ▾", Color.parseColor("#0D9488"), Color.WHITE) {
            hide()
            onMinimize()
        }, marginStart(8))
    }

    private fun barButton(label: String, bg: Int, fg: Int, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        textSize = 13f
        setTextColor(fg)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(6), dp(12), dp(6))
        background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(10).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun marginStart(startDp: Int) = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
        marginStart = dp(startDp)
    }

    private fun showKeyboard() {
        keyboardPanel.visibility = View.VISIBLE
    }

    private fun hideKeyboard() {
        keyboardPanel.visibility = View.GONE
    }

    private fun rebuildKeyboard() {
        keyboardPanel.removeAllViews()
        val rows = if (numericMode) {
            listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("-", "/", ":", ";", "(", ")", "&", "@", ".", ","),
                listOf("ABC", "?", "!", "'", "\"", "_", "+", "=", "⌫"),
            )
        } else {
            val l1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
            val l2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
            val l3 = listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫")
            val xform: (String) -> String = { k -> if (shiftOn && k.length == 1 && k[0].isLetter()) k.uppercase() else k }
            listOf(l1.map(xform), l2.map(xform), l3.map(xform))
        }
        for (row in rows) {
            val rowView = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            for (key in row) {
                rowView.addView(keyButton(key, 1f))
            }
            keyboardPanel.addView(rowView, LinearLayout.LayoutParams(MATCH_PARENT, dp(36)).apply {
                bottomMargin = dp(4)
            })
        }
        val bottomRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        bottomRow.addView(keyButton(if (numericMode) "ABC" else "123", 1.3f))
        bottomRow.addView(keyButton("Space", 4f))
        bottomRow.addView(keyButton("Go", 1.5f, bgColor = Color.parseColor("#0D9488")))
        bottomRow.addView(keyButton("Hide", 1.3f, bgColor = Color.parseColor("#334155")))
        keyboardPanel.addView(bottomRow, LinearLayout.LayoutParams(MATCH_PARENT, dp(36)))
    }

    private fun keyButton(label: String, weight: Float, bgColor: Int = Color.parseColor("#1E293B")): TextView =
        TextView(context).apply {
            text = label
            textSize = 14f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = dp(6).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, MATCH_PARENT, weight).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            setOnClickListener { onKeyPressed(label) }
        }

    private fun onKeyPressed(label: String) {
        when (label) {
            "⇧" -> {
                shiftOn = !shiftOn
                rebuildKeyboard()
            }
            "123", "ABC" -> {
                numericMode = !numericMode
                rebuildKeyboard()
            }
            "Hide" -> hideKeyboard()
            "⌫" -> evalJs(
                "(function(){var e=document.activeElement;if(!e)return;" +
                    "if(e.value!==undefined){var s=e.selectionStart||e.value.length;if(s>0){" +
                    "e.value=e.value.slice(0,s-1)+e.value.slice(e.selectionEnd||s);" +
                    "e.setSelectionRange(s-1,s-1);e.dispatchEvent(new Event('input',{bubbles:true}));}}})();"
            )
            "Space" -> insertText(" ")
            "Go" -> {
                evalJs(
                    "(function(){var e=document.activeElement;if(!e)return;" +
                        "var ev={key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true};" +
                        "e.dispatchEvent(new KeyboardEvent('keydown',ev));" +
                        "e.dispatchEvent(new KeyboardEvent('keypress',ev));" +
                        "e.dispatchEvent(new KeyboardEvent('keyup',ev));" +
                        "if(e.form){e.form.dispatchEvent(new Event('submit',{bubbles:true,cancelable:true}));e.form.submit&&e.form.submit();}})();"
                )
                hideKeyboard()
            }
            else -> {
                insertText(label)
                if (shiftOn) {
                    shiftOn = false
                    rebuildKeyboard()
                }
            }
        }
    }

    private fun insertText(text: String) {
        val quoted = JSONObject.quote(text)
        evalJs(
            "(function(){var e=document.activeElement;if(!e)return;" +
                "if(e.value!==undefined){var s=e.selectionStart??e.value.length,end=e.selectionEnd??s;" +
                "e.value=e.value.slice(0,s)+$quoted+e.value.slice(end);" +
                "var p=s+$quoted.length;e.setSelectionRange&&e.setSelectionRange(p,p);" +
                "e.dispatchEvent(new Event('input',{bubbles:true}));" +
                "}else if(e.isContentEditable){document.execCommand('insertText',false,$quoted);}})();"
        )
    }

    private fun injectFocusHook() {
        evalJs(
            "(function(){if(window.__aaFocusHook)return;window.__aaFocusHook=true;" +
                "document.addEventListener('focusin',function(ev){var t=ev.target;" +
                "if(t&&(t.tagName==='INPUT'||t.tagName==='TEXTAREA'||t.isContentEditable)){" +
                "window.AaBrowserBridge&&window.AaBrowserBridge.onInputFocused();}},true);})();"
        )
    }

    private fun evalJs(script: String) {
        webView.evaluateJavascript(script, null)
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics,
    ).toInt()

    companion object {
        const val YOUTUBE_URL = "https://m.youtube.com"

        /**
         * Attaches a draggable round floating YouTube button and a fullscreen [CarBrowserOverlay]
         * onto [container], returning a controller handle to open the browser or clean up.
         */
        @SuppressLint("ClickableViewAccessibility")
        fun attachTo(context: Context, container: FrameLayout, videoAnchor: View? = null): Handle {
            val dp: (Int) -> Int = { v ->
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
            }
            val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
            var downRawX = 0f
            var downRawY = 0f
            var startX = 0f
            var startY = 0f
            var dragged = false
            var userMoved = false

            lateinit var fab: ImageView
            val browser = CarBrowserOverlay(context) {
                fab.visibility = View.VISIBLE
            }.apply {
                visibility = View.GONE
            }

            fab = ImageView(context).apply {
                setImageResource(R.drawable.ic_youtube_circle)
                scaleType = ImageView.ScaleType.FIT_CENTER
                elevation = dp(6).toFloat()
                visibility = View.GONE
                setOnTouchListener { v, ev ->
                    when (ev.actionMasked) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            downRawX = ev.rawX
                            downRawY = ev.rawY
                            startX = v.x
                            startY = v.y
                            dragged = false
                            true
                        }
                        android.view.MotionEvent.ACTION_MOVE -> {
                            val dx = ev.rawX - downRawX
                            val dy = ev.rawY - downRawY
                            if (!dragged && (dx * dx + dy * dy) > slop * slop) {
                                dragged = true
                                userMoved = true
                            }
                            if (dragged) {
                                val maxX = (container.width - v.width).coerceAtLeast(0).toFloat()
                                val maxY = (container.height - v.height).coerceAtLeast(0).toFloat()
                                v.x = (startX + dx).coerceIn(0f, maxX)
                                v.y = (startY + dy).coerceIn(0f, maxY)
                            }
                            true
                        }
                        android.view.MotionEvent.ACTION_UP -> {
                            if (!dragged) {
                                fab.visibility = View.GONE
                                browser.show(YOUTUBE_URL)
                            }
                            true
                        }
                        else -> false
                    }
                }
            }

            container.addView(fab, LayoutParams(dp(38), dp(38)).apply {
                gravity = Gravity.TOP or Gravity.START
            })
            fun positionDefault() {
                if (userMoved || container.width <= 0) return
                val anchor = videoAnchor?.takeIf { it.width > 0 && it.height > 0 } ?: container
                val targetSize = (anchor.height * 0.1045f).toInt().coerceAtLeast(dp(24))
                val lp = fab.layoutParams
                if (lp.width != targetSize || lp.height != targetSize) {
                    lp.width = targetSize
                    lp.height = targetSize
                    fab.layoutParams = lp
                }
                val targetX = (anchor.right - targetSize - anchor.width * 0.0115f)
                    .coerceIn(0f, (container.width - targetSize).coerceAtLeast(0).toFloat())
                val targetY = (anchor.top + anchor.height * 0.248f - targetSize / 2f)
                    .coerceIn(0f, (container.height - targetSize).coerceAtLeast(0).toFloat())
                fab.x = targetX
                fab.y = targetY
            }
            fab.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionDefault() }
            videoAnchor?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fab.post { positionDefault() } }
            container.addView(browser, LayoutParams(MATCH_PARENT, MATCH_PARENT))
            return Handle(fab, browser)
        }
    }

    class Handle(
        private val fab: View,
        private val browser: CarBrowserOverlay,
    ) {
        private var aaReady = false

        fun onAaReady() {
            if (aaReady) return
            aaReady = true
            fab.postDelayed({
                if (aaReady && browser.visibility != View.VISIBLE) {
                    fab.alpha = 0f
                    fab.visibility = View.VISIBLE
                    fab.animate().alpha(1f).setDuration(250).start()
                }
            }, 1200L)
        }

        fun open(url: String = YOUTUBE_URL) {
            fab.visibility = View.GONE
            browser.show(url)
        }

        fun destroy() {
            browser.destroy()
        }
    }
}
