package com.phantom.browser

import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.snackbar.Snackbar

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var urlBar: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var shieldButton: ImageButton
    private lateinit var menuButton: ImageButton
    private lateinit var backButton: ImageButton
    private lateinit var forwardButton: ImageButton
    private lateinit var refreshButton: ImageButton
    private lateinit var blockedCounter: TextView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var toolbar: LinearLayout

    private lateinit var adBlockEngine: AdBlockEngine
    private lateinit var chromeClient: PhantomChromeClient
    private lateinit var prefs: SharedPreferences

    private var blockedCount = 0
    private var totalBlockedSession = 0
    private var isVideoPlaying = false
    private var videoAspectRatio = Rational(16, 9)
    private var isInPipMode = false

    companion object {
        private const val HOME_URL = "https://www.google.com"
        private const val PREFS_NAME = "phantom_prefs"
        private const val KEY_SHIELD_MODE = "shield_mode"
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Secure the window — prevent screenshots in private mode
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        adBlockEngine = AdBlockEngine(this)

        // Restore shield mode
        val savedMode = prefs.getString(KEY_SHIELD_MODE, "AGGRESSIVE")
        adBlockEngine.shieldMode = if (savedMode == "RELAXED") {
            AdBlockEngine.ShieldMode.RELAXED
        } else {
            AdBlockEngine.ShieldMode.AGGRESSIVE
        }

        initViews()
        setupWebView()
        setupListeners()

        // Handle intent URLs
        val intentUrl = intent?.data?.toString()
        if (intentUrl != null) {
            loadUrl(intentUrl)
        } else {
            loadUrl(HOME_URL)
        }

        updateShieldUI()
    }

    private fun initViews() {
        webView = findViewById(R.id.webView)
        urlBar = findViewById(R.id.urlBar)
        progressBar = findViewById(R.id.progressBar)
        shieldButton = findViewById(R.id.shieldButton)
        menuButton = findViewById(R.id.menuButton)
        backButton = findViewById(R.id.backButton)
        forwardButton = findViewById(R.id.forwardButton)
        refreshButton = findViewById(R.id.refreshButton)
        blockedCounter = findViewById(R.id.blockedCounter)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        fullscreenContainer = findViewById(R.id.fullscreenContainer)
        toolbar = findViewById(R.id.toolbar)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setSupportMultipleWindows(false) // Block popup windows
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.mediaPlaybackRequiresUserGesture = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.safeBrowsingEnabled = true

        // Set a desktop-like user agent to avoid mobile ad-heavy pages
        settings.userAgentString = buildUserAgent()

        // Disable third-party cookies
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptThirdPartyCookies(webView, false)

        // Setup WebView client with ad blocking
        val webViewClient = PhantomWebViewClient(
            adBlockEngine = adBlockEngine,
            onPageStarted = { url ->
                runOnUiThread {
                    urlBar.setText(url)
                    blockedCount = 0
                    updateBlockedCounter()
                }
            },
            onPageFinished = { _ ->
                runOnUiThread {
                    swipeRefresh.isRefreshing = false
                    updateNavigationButtons()
                }
            },
            onBlockedRequest = {
                blockedCount++
                totalBlockedSession++
                runOnUiThread { updateBlockedCounter() }
            }
        )
        webView.webViewClient = webViewClient

        // Setup Chrome client
        chromeClient = PhantomChromeClient(
            onProgressChanged = { progress ->
                runOnUiThread {
                    progressBar.progress = progress
                    progressBar.visibility = if (progress < 100) View.VISIBLE else View.GONE
                }
            },
            onTitleChanged = { _ -> },
            onBlockedPopup = {
                blockedCount++
                totalBlockedSession++
                runOnUiThread {
                    updateBlockedCounter()
                }
            }
        )
        chromeClient.setFullscreenContainer(fullscreenContainer)
        webView.webChromeClient = chromeClient

        // Disable long press (prevents "open in new tab" popups)
        webView.setOnLongClickListener { true }

        // Add JavaScript bridge for PiP communication
        webView.addJavascriptInterface(PhantomBridge(), "PhantomBridge")
    }

    /**
     * JavaScript bridge — receives video state from injected scripts.
     */
    inner class PhantomBridge {
        @JavascriptInterface
        fun onVideoPlay(width: Int, height: Int) {
            isVideoPlaying = true
            if (width > 0 && height > 0) {
                videoAspectRatio = Rational(width, height)
            }
        }

        @JavascriptInterface
        fun onVideoPause() {
            isVideoPlaying = false
        }
    }

    /**
     * Enter Picture-in-Picture mode.
     */
    private fun enterPiP() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(videoAspectRatio)
                .build()
            try {
                enterPictureInPictureMode(params)
            } catch (e: Exception) {
                Snackbar.make(webView, "PiP not available", Snackbar.LENGTH_SHORT)
                    .setBackgroundTint(Color.parseColor("#1a1a2e"))
                    .setTextColor(Color.WHITE)
                    .show()
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Auto-enter PiP when user presses home while video is playing
        if (isVideoPlaying) {
            enterPiP()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            // Hide UI elements in PiP
            toolbar.visibility = View.GONE
            findViewById<LinearLayout>(R.id.bottomNav)?.visibility = View.GONE
        } else {
            // Restore UI
            toolbar.visibility = View.VISIBLE
            findViewById<LinearLayout>(R.id.bottomNav)?.visibility = View.VISIBLE
        }
    }

    private fun buildUserAgent(): String {
        return "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0.0.0 Mobile Safari/537.36 Phantom/1.0"
    }

    private fun setupListeners() {
        // URL bar
        urlBar.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                val input = urlBar.text.toString().trim()
                if (input.isNotEmpty()) {
                    loadUrl(processInput(input))
                    hideKeyboard()
                }
                true
            } else false
        }

        urlBar.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                urlBar.selectAll()
            }
        }

        // Shield toggle
        shieldButton.setOnClickListener {
            toggleShieldMode()
        }

        // Navigation
        backButton.setOnClickListener {
            if (webView.canGoBack()) webView.goBack()
        }

        forwardButton.setOnClickListener {
            if (webView.canGoForward()) webView.goForward()
        }

        refreshButton.setOnClickListener {
            webView.reload()
        }

        // PiP
        findViewById<ImageButton>(R.id.pipButton).setOnClickListener {
            enterPiP()
        }

        // Menu
        menuButton.setOnClickListener {
            showMenu()
        }

        // Swipe to refresh
        swipeRefresh.setOnRefreshListener {
            webView.reload()
        }
        swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.phantom_accent)
        )
    }

    private fun processInput(input: String): String {
        // Check if it's a URL
        if (input.contains(".") && !input.contains(" ")) {
            return if (input.startsWith("http://") || input.startsWith("https://")) {
                input
            } else {
                "https://$input"
            }
        }
        // Otherwise, search
        return "https://www.google.com/search?q=${Uri.encode(input)}"
    }

    private fun loadUrl(url: String) {
        webView.loadUrl(url)
        urlBar.setText(url)
    }

    private fun toggleShieldMode() {
        adBlockEngine.shieldMode = if (adBlockEngine.shieldMode == AdBlockEngine.ShieldMode.AGGRESSIVE) {
            AdBlockEngine.ShieldMode.RELAXED
        } else {
            AdBlockEngine.ShieldMode.AGGRESSIVE
        }

        // Save preference
        prefs.edit()
            .putString(KEY_SHIELD_MODE, adBlockEngine.shieldMode.name)
            .apply()

        updateShieldUI()

        val modeName = if (adBlockEngine.shieldMode == AdBlockEngine.ShieldMode.AGGRESSIVE) {
            "AGGRESSIVE — Maximum Protection"
        } else {
            "RELAXED — Bare Minimum Ads Allowed"
        }
        Snackbar.make(webView, "Shield: $modeName", Snackbar.LENGTH_SHORT)
            .setBackgroundTint(Color.parseColor("#1a1a2e"))
            .setTextColor(Color.WHITE)
            .show()

        // Reload page with new shield mode
        webView.reload()
    }

    private fun updateShieldUI() {
        if (adBlockEngine.shieldMode == AdBlockEngine.ShieldMode.AGGRESSIVE) {
            shieldButton.setImageResource(R.drawable.ic_shield_on)
            shieldButton.setColorFilter(ContextCompat.getColor(this, R.color.shield_active))
        } else {
            shieldButton.setImageResource(R.drawable.ic_shield_off)
            shieldButton.setColorFilter(ContextCompat.getColor(this, R.color.shield_relaxed))
        }
    }

    private fun updateBlockedCounter() {
        blockedCounter.text = blockedCount.toString()
        blockedCounter.visibility = if (blockedCount > 0) View.VISIBLE else View.GONE
    }

    private fun updateNavigationButtons() {
        backButton.alpha = if (webView.canGoBack()) 1.0f else 0.3f
        forwardButton.alpha = if (webView.canGoForward()) 1.0f else 0.3f
    }

    private fun showMenu() {
        val dialog = BottomSheetDialog(this, R.style.BottomSheetStyle)
        val view = layoutInflater.inflate(R.layout.bottom_menu, null)
        dialog.setContentView(view)

        view.findViewById<LinearLayout>(R.id.menuHome).setOnClickListener {
            loadUrl(HOME_URL)
            dialog.dismiss()
        }

        view.findViewById<LinearLayout>(R.id.menuCopyUrl).setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("URL", webView.url))
            Snackbar.make(webView, "URL copied", Snackbar.LENGTH_SHORT)
                .setBackgroundTint(Color.parseColor("#1a1a2e"))
                .setTextColor(Color.WHITE)
                .show()
            dialog.dismiss()
        }

        view.findViewById<LinearLayout>(R.id.menuShare).setOnClickListener {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, webView.url)
            }
            startActivity(Intent.createChooser(shareIntent, "Share URL"))
            dialog.dismiss()
        }

        view.findViewById<LinearLayout>(R.id.menuDesktopMode).setOnClickListener {
            val settings = webView.settings
            val isMobile = settings.userAgentString.contains("Mobile")
            settings.userAgentString = if (isMobile) {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 Phantom/1.0"
            } else {
                buildUserAgent()
            }
            webView.reload()
            Snackbar.make(webView, if (isMobile) "Desktop mode" else "Mobile mode", Snackbar.LENGTH_SHORT)
                .setBackgroundTint(Color.parseColor("#1a1a2e"))
                .setTextColor(Color.WHITE)
                .show()
            dialog.dismiss()
        }

        view.findViewById<LinearLayout>(R.id.menuClearData).setOnClickListener {
            clearBrowsingData()
            dialog.dismiss()
        }

        view.findViewById<LinearLayout>(R.id.menuStats).setOnClickListener {
            showStats()
            dialog.dismiss()
        }

        // Show session blocked count in menu
        view.findViewById<TextView>(R.id.menuSessionBlocked)?.text =
            "Blocked this session: $totalBlockedSession"

        dialog.show()
    }

    private fun clearBrowsingData() {
        AlertDialog.Builder(this, R.style.DialogStyle)
            .setTitle("Clear Browsing Data")
            .setMessage("This will clear all cookies, cache, and browsing history.")
            .setPositiveButton("Clear") { _, _ ->
                webView.clearCache(true)
                webView.clearHistory()
                webView.clearFormData()
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()

                Snackbar.make(webView, "Browsing data cleared", Snackbar.LENGTH_SHORT)
                    .setBackgroundTint(Color.parseColor("#1a1a2e"))
                    .setTextColor(Color.WHITE)
                    .show()
                loadUrl(HOME_URL)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showStats() {
        val mode = if (adBlockEngine.shieldMode == AdBlockEngine.ShieldMode.AGGRESSIVE) {
            "AGGRESSIVE"
        } else {
            "RELAXED"
        }

        AlertDialog.Builder(this, R.style.DialogStyle)
            .setTitle("⚡ Phantom Stats")
            .setMessage(
                "Shield Mode: $mode\n\n" +
                "Blocked this page: $blockedCount\n" +
                "Blocked this session: $totalBlockedSession\n\n" +
                "Popups blocked: ✓\n" +
                "Trackers blocked: ✓\n" +
                "Redirect protection: ✓\n" +
                "Anti-adblock bypass: ✓\n" +
                "Crypto miners blocked: ✓\n" +
                "Notification spam blocked: ✓"
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(urlBar.windowToken, 0)
        urlBar.clearFocus()
    }

    override fun onBackPressed() {
        when {
            chromeClient.isInFullscreen() -> chromeClient.exitFullscreen()
            webView.canGoBack() -> webView.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent?.data?.toString()?.let { loadUrl(it) }
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        // Clean up on exit — private browsing
        webView.clearCache(true)
        webView.clearHistory()
        webView.clearFormData()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        webView.destroy()
        super.onDestroy()
    }
}
