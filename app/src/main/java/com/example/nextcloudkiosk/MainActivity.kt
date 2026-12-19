package com.example.nextcloudkiosk

import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Patterns
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var webView: WebView

    private val longPressHandler = Handler(Looper.getMainLooper())
    private var longPressRunnable: Runnable? = null

    companion object {
        private const val PREFS_NAME = "kiosk_prefs"
        private const val KEY_URL = "server_url"
        private const val LONG_PRESS_MS = 3000L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        hideSystemBars()

        val savedUrl = prefs.getString(KEY_URL, null)
        if (savedUrl.isNullOrBlank()) {
            showUrlSetupScreen(null)
        } else {
            showWebView(savedUrl)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                )
        }
    }

    // ---- First-run / "change server" screen ----

    private fun showUrlSetupScreen(prefillUrl: String?) {
        try {
            stopLockTask()
        } catch (e: Exception) {
            // not pinned yet, ignore
        }

        val density = resources.displayMetrics.density
        val padding = (32 * density).toInt()

        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(padding, padding * 3, padding, padding)

        val label = TextView(this)
        label.text = "Enter your Nextcloud server address"
        label.textSize = 18f
        label.setPadding(0, 0, 0, padding)
        container.addView(label)

        val input = EditText(this)
        input.hint = "https://your-nextcloud-url"
        if (prefillUrl != null) input.setText(prefillUrl)
        container.addView(input)

        val button = Button(this)
        button.text = "Save and continue"
        val buttonParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        buttonParams.topMargin = padding
        button.layoutParams = buttonParams
        container.addView(button)

        setContentView(container)

        button.setOnClickListener {
            var url = input.text.toString().trim()
            if (url.isBlank()) {
                Toast.makeText(this, "Please enter a URL", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "https://$url"
            }
            if (!Patterns.WEB_URL.matcher(url).matches()) {
                Toast.makeText(this, "That doesn't look like a valid URL", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.edit().putString(KEY_URL, url).apply()
            showWebView(url)
        }
    }

    // ---- Fullscreen kiosk WebView ----

    private fun showWebView(url: String) {
        webView = WebView(this)
        setContentView(webView)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        webView.settings.loadWithOverviewMode = true
        webView.settings.useWideViewPort = true
        webView.settings.cacheMode = WebSettings.LOAD_DEFAULT

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                // Keep every navigation inside this WebView -- never hand off
                // to Chrome or any other app, so the user can't end up "outside".
                return false
            }
        }
        webView.webChromeClient = WebChromeClient()

        // Hold anywhere on screen for 3 seconds to open the hidden maintenance
        // menu (change server address or exit). This is the only way out.
        webView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    longPressRunnable = Runnable { showMaintenanceMenu(url) }
                    longPressHandler.postDelayed(longPressRunnable!!, LONG_PRESS_MS)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_MOVE -> {
                    longPressRunnable?.let { longPressHandler.removeCallbacks(it) }
                }
            }
            false // don't swallow the touch -- let the page handle it normally too
        }

        webView.loadUrl(url)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                }
                // No history to go back to -- swallow the press, stay put.
            }
        })

        try {
            startLockTask()
        } catch (e: Exception) {
            // Some OEMs restrict this; the app still runs fullscreen,
            // it just won't be pinned against the overview/recents screen.
        }
    }

    private fun showMaintenanceMenu(currentUrl: String) {
        AlertDialog.Builder(this)
            .setTitle("Kiosk maintenance")
            .setMessage("What would you like to do?")
            .setPositiveButton("Change server address") { _, _ ->
                showUrlSetupScreen(currentUrl)
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Exit app") { _, _ ->
                try {
                    stopLockTask()
                } catch (e: Exception) {
                    // ignore
                }
                finish()
            }
            .show()
    }
}
