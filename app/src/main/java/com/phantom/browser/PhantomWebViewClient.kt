package com.phantom.browser

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.*
import android.util.Log

class PhantomWebViewClient(
    private val adBlockEngine: AdBlockEngine,
    private val onPageStarted: (String) -> Unit,
    private val onPageFinished: (String) -> Unit,
    private val onBlockedRequest: () -> Unit,
) : WebViewClient() {

    companion object {
        private const val TAG = "PhantomWebClient"
    }

    private var currentPageUrl: String? = null
    private var blockedCount = 0

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val url = request?.url?.toString() ?: return super.shouldInterceptRequest(view, request)

        if (adBlockEngine.shouldBlockRequest(url, currentPageUrl)) {
            blockedCount++
            onBlockedRequest()
            Log.d(TAG, "BLOCKED: $url")
            // Return empty response
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                "".byteInputStream()
            )
        }

        return super.shouldInterceptRequest(view, request)
    }

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?
    ): Boolean {
        val url = request?.url?.toString() ?: return false
        val lowerUrl = url.lowercase()

        // Block known ad/redirect URLs
        if (adBlockEngine.shouldBlockRequest(url, currentPageUrl)) {
            Log.d(TAG, "BLOCKED navigation: $url")
            onBlockedRequest()
            return true
        }

        // Block intent:// scheme hijacking (common on streaming sites)
        if (lowerUrl.startsWith("intent://") ||
            lowerUrl.startsWith("market://") ||
            lowerUrl.startsWith("play.google.com/store")) {
            Log.d(TAG, "BLOCKED intent/market redirect: $url")
            return true
        }

        // Block javascript: scheme
        if (lowerUrl.startsWith("javascript:")) {
            return true
        }

        // Block data: URLs that aren't images/media
        if (lowerUrl.startsWith("data:") &&
            !lowerUrl.startsWith("data:image/") &&
            !lowerUrl.startsWith("data:video/") &&
            !lowerUrl.startsWith("data:audio/")) {
            return true
        }

        // Allow navigation to same domain or user-initiated
        if (request?.isForMainFrame == true && request.hasGesture()) {
            currentPageUrl = url
            return false
        }

        // Block non-gesture-initiated cross-domain navigations (popup redirects)
        if (request?.isForMainFrame == true && !request.hasGesture()) {
            val currentDomain = extractDomain(currentPageUrl ?: "")
            val newDomain = extractDomain(url)
            if (currentDomain.isNotEmpty() && newDomain != currentDomain) {
                Log.d(TAG, "BLOCKED auto-redirect: $currentDomain -> $newDomain")
                onBlockedRequest()
                return true
            }
        }

        currentPageUrl = url
        return false
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        currentPageUrl = url
        blockedCount = 0
        url?.let { onPageStarted(it) }

        // Inject CSS to hide ad elements immediately
        view?.evaluateJavascript(
            """
            (function() {
                var style = document.createElement('style');
                style.textContent = `${PopupKiller.getAdHideCSS()}`;
                (document.head || document.documentElement).appendChild(style);
            })();
            """.trimIndent(),
            null
        )
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        url?.let { onPageFinished(it) }

        // Inject the full popup killer script
        view?.evaluateJavascript(PopupKiller.getKillScript(), null)

        // Re-inject CSS
        view?.evaluateJavascript(
            """
            (function() {
                var style = document.createElement('style');
                style.textContent = `${PopupKiller.getAdHideCSS()}`;
                (document.head || document.documentElement).appendChild(style);
            })();
            """.trimIndent(),
            null
        )
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        // Don't show errors for blocked resources
        if (request?.isForMainFrame == false) return
        super.onReceivedError(view, request, error)
    }

    private fun extractDomain(url: String): String {
        return try {
            Uri.parse(url).host?.lowercase()?.removePrefix("www.") ?: ""
        } catch (e: Exception) { "" }
    }
}
