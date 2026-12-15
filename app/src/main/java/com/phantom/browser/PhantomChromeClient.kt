package com.phantom.browser

import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.*
import android.widget.FrameLayout

class PhantomChromeClient(
    private val onProgressChanged: (Int) -> Unit,
    private val onTitleChanged: (String) -> Unit,
    private val onBlockedPopup: () -> Unit,
) : WebChromeClient() {

    private var customView: View? = null
    private var customViewCallback: CustomViewCallback? = null
    private var fullscreenContainer: FrameLayout? = null

    fun setFullscreenContainer(container: FrameLayout) {
        fullscreenContainer = container
    }

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        onProgressChanged(newProgress)
    }

    override fun onReceivedTitle(view: WebView?, title: String?) {
        super.onReceivedTitle(view, title)
        title?.let { onTitleChanged(it) }
    }

    // BLOCK ALL POPUP WINDOWS
    override fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?
    ): Boolean {
        // Block ALL popups - even user-gesture ones from ad-heavy sites
        onBlockedPopup()
        return false
    }

    // Block JavaScript alerts (commonly used for scam popups)
    override fun onJsAlert(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        result?.cancel()
        return true
    }

    // Block JavaScript confirms
    override fun onJsConfirm(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        result?.cancel()
        return true
    }

    // Block JavaScript prompts
    override fun onJsPrompt(
        view: WebView?,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult?
    ): Boolean {
        result?.cancel()
        return true
    }

    // Block beforeunload dialogs
    override fun onJsBeforeUnload(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        result?.confirm()
        return true
    }

    // Block geolocation requests
    override fun onGeolocationPermissionsShowPrompt(
        origin: String?,
        callback: GeolocationPermissions.Callback?
    ) {
        callback?.invoke(origin, false, false)
    }

    // Block permission requests (notifications, etc.)
    override fun onPermissionRequest(request: PermissionRequest?) {
        // Only allow media playback permissions
        val resources = request?.resources ?: return
        val allowed = resources.filter {
            it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID ||
            it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
        }
        if (allowed.isNotEmpty()) {
            request.grant(allowed.toTypedArray())
        } else {
            request.deny()
        }
    }

    // Handle fullscreen video
    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
        customView = view
        customViewCallback = callback
        fullscreenContainer?.let {
            it.addView(view)
            it.visibility = View.VISIBLE
        }
    }

    override fun onHideCustomView() {
        fullscreenContainer?.let {
            it.removeAllViews()
            it.visibility = View.GONE
        }
        customViewCallback?.onCustomViewHidden()
        customView = null
        customViewCallback = null
    }

    fun isInFullscreen(): Boolean = customView != null

    fun exitFullscreen() {
        onHideCustomView()
    }

    // Block file chooser (often used for phishing)
    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
    ): Boolean {
        filePathCallback?.onReceiveValue(null)
        return true
    }
}
