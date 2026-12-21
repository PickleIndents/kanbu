package com.ricky.kanbu.ui.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream

/**
 * Opens an episode's page out of sight, muted, just long enough to catch its video, so the next episode can be ready
 * before this one ends, or be found on tapping Next, without leaving the player. Pages that need a tap to start time out.
 */
object PagePrefetch {
    private const val TIMEOUT_MS = 30_000L

    /** Keeps every video on the page silent, for WebViews too old to mute the page as a whole. */
    private val MUTE_JS = """
        (function () {
          function mute(e) { var m = e.target; if (m && 'muted' in m && !m.muted) m.muted = true; }
          ['play', 'playing', 'volumechange', 'loadstart'].forEach(function (t) { document.addEventListener(t, mute, true); });
          var play = HTMLMediaElement.prototype.play;
          HTMLMediaElement.prototype.play = function () { this.muted = true; return play.apply(this, arguments); };
        })();
    """.trimIndent()

    /**
     * The video on [url], or null when none turned up or the site showed a different episode. Call on the main thread.
     * [asked]: the user is waiting for it, so go ahead even on a WebView too old to silence the page for certain.
     */
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    suspend fun catchEpisode(activity: Activity, url: String, episode: Int, asked: Boolean): WebStream? {
        // Without muting, the hidden page would talk over the episode being watched.
        val canMute = WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO)
        val canScript = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (!canMute && !canScript && !asked) return null
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return null
        AdBlocker.init(activity)
        val found = CompletableDeferred<Boolean>()
        val catcher = MediaCatcher { found.complete(true) }
        val site = AdBlocker.site(Uri.parse(url).host)
        val web = WebView(activity)
        try {
            if (canMute) WebViewCompat.setAudioMuted(web, true)
            else if (canScript) WebViewCompat.addDocumentStartJavaScript(web, MUTE_JS, setOf("*"))
            web.setBackgroundColor(Color.BLACK)
            web.isFocusable = false
            web.isFocusableInTouchMode = false
            web.setOnTouchListener { _, _ -> true }
            with(web.settings) {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                // Popups are asked for through onCreateWindow, which refuses them all.
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = userAgentString.replace("; wv", "").replace(Regex("Version/\\S+ "), "")
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
            web.webChromeClient = SilentChrome()
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    if (!request.isForMainFrame) {
                        if (AdBlocker.isBlocked(request.url.host)) {
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        catcher.onRequest(request)
                    }
                    return null
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    if (uri.scheme?.lowercase() !in setOf("http", "https")) return uri.scheme?.lowercase() !in setOf("about", "data", "blob")
                    // Scripts sending the whole page to another site are ads.
                    return request.isForMainFrame && !request.isRedirect && AdBlocker.site(uri.host) != site
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    if (!canScript) {
                        if (!canMute) view.evaluateJavascript(MUTE_JS, null)
                        view.evaluateJavascript(MediaCatcher.UNSANDBOX_JS, null)
                    }
                }

                // Unhandled, a crashed page takes the whole app down with it.
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    found.complete(false)
                    return true
                }
            }
            if (canScript) {
                WebViewCompat.addDocumentStartJavaScript(web, MediaCatcher.UNSANDBOX_JS, setOf("*"))
                if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                    WebViewCompat.addWebMessageListener(web, "kanbuMedia", setOf("*")) { _, message, _, _, _ ->
                        message.data?.let(catcher::onReport)
                    }
                    WebViewCompat.addDocumentStartJavaScript(web, MediaCatcher.MEDIA_HOOK_JS, setOf("*"))
                }
            }
            // Behind the player, not detached: pages that aren't on screen often don't start their video.
            root.addView(web, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            web.loadUrl(url)
            if (withTimeoutOrNull(TIMEOUT_MS) { found.await() } != true) return null
            delay(MediaCatcher.SUBTITLE_WAIT_MS)
            val page = web.url ?: url
            // Some sites open the newest episode when the one asked for isn't out yet.
            if (MediaCatcher.episodeIn(page).let { it != null && it != episode }) return null
            return catcher.stream(page, web.title.orEmpty(), web.settings.userAgentString)
        } finally {
            web.stopLoading()
            root.removeView(web)
            web.destroy()
        }
    }

    /** Nothing the hidden page does may reach the screen: no popups and no dialogs. */
    private class SilentChrome : WebChromeClient() {
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message) = false
        override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean { result.cancel(); return true }
        override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean { result.cancel(); return true }
        override fun onJsPrompt(view: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
            result.cancel()
            return true
        }
        override fun onJsBeforeUnload(view: WebView, url: String?, message: String?, result: JsResult): Boolean { result.confirm(); return true }
    }
}
