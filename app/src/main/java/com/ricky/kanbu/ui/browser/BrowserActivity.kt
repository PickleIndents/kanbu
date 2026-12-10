package com.ricky.kanbu.ui.browser

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import com.ricky.kanbu.ui.components.KanbuToggle
import com.ricky.kanbu.ui.components.OptionsSheetRow
import com.ricky.kanbu.ui.components.OptionsSheetWindow
import com.ricky.kanbu.ui.components.OptionItem
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.widget.Toast
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ricky.kanbu.BuildConfig
import com.ricky.kanbu.ui.theme.Kanbu
import com.ricky.kanbu.ui.theme.KanbuTheme
import java.io.ByteArrayInputStream

/** In-app browser: a WebView with host-based ad blocking, popup blocking and fullscreen video. */
class BrowserActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_URL = "url"
        private const val PREFS = "browser"
        private const val KEY_ADBLOCK = "adblock"
        private const val KEY_ASK_PLAYBACK = "ask_playback"
        private const val KEY_AUTO_KANBU = "auto_play_in_kanbu"
        /** Reports HLS playlists by content, whatever their address: fetch and XHR responses starting with #EXTM3U. */
        private val MEDIA_HOOK_JS = """
            (function () {
              if (window.__kanbuMedia) return; window.__kanbuMedia = 1;
              function report(u) {
                try { kanbuMedia.postMessage(JSON.stringify({ u: new URL(u, location.href).href, r: location.href })); } catch (e) {}
              }
              function isPlaylist(t) { return typeof t === 'string' && t.slice(0, 7) === '#EXTM3U'; }
              var origFetch = window.fetch;
              if (origFetch) window.fetch = function () {
                return origFetch.apply(this, arguments).then(function (res) {
                  try {
                    var type = (res.headers.get('content-type') || '').toLowerCase();
                    var len = parseInt(res.headers.get('content-length') || '0', 10);
                    // Playlists are small text; skip video segments and images.
                    if (type.indexOf('mpegurl') >= 0) report(res.url);
                    else if (!/video|audio|image|font|mp2t/.test(type) && (!len || len < 300000))
                      res.clone().text().then(function (t) { if (isPlaylist(t)) report(res.url); }).catch(function () {});
                  } catch (e) {}
                  return res;
                });
              };
              var open = XMLHttpRequest.prototype.open;
              XMLHttpRequest.prototype.open = function () {
                this.addEventListener('load', function () {
                  try {
                    if ((this.responseType === '' || this.responseType === 'text') && isPlaylist(this.responseText)) report(this.responseURL);
                  } catch (e) {}
                });
                return open.apply(this, arguments);
              };
            })();
        """.trimIndent()

        /** Waits this long after a video is found before auto-opening it, so the page's subtitles are caught too. */
        private const val AUTO_OPEN_DELAY_MS = 1500L
        private val MEDIA_EXT = listOf(".m3u8", ".mp4", ".webm", ".mkv", ".vtt", ".srt", ".ass")
        private val PROXY_PARAMS = listOf("url", "u", "src", "file")

        /**
         * Some sites sandbox their player iframe to stop its popups, and the players refuse to run sandboxed
         * ("Sandboxed player not allowed"). This browser blocks popups itself, so strip the sandbox and reload the frame.
         */
        private val UNSANDBOX_JS = """
            (function () {
              if (window.__kanbuUnsandbox) return;
              window.__kanbuUnsandbox = true;
              function fix(f) {
                if (!f.hasAttribute('sandbox')) return;
                f.removeAttribute('sandbox');
                var src = f.getAttribute('src');
                if (src) { f.setAttribute('src', 'about:blank'); f.setAttribute('src', src); }
              }
              function scan(n) {
                if (n.tagName === 'IFRAME') fix(n);
                if (n.querySelectorAll) n.querySelectorAll('iframe[sandbox]').forEach(fix);
              }
              new MutationObserver(function (ms) {
                ms.forEach(function (m) { if (m.type === 'attributes') fix(m.target); else m.addedNodes.forEach(scan); });
              }).observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ['sandbox'] });
              if (document.readyState !== 'loading') scan(document);
              else document.addEventListener('DOMContentLoaded', function () { scan(document); });
            })();
        """.trimIndent()

        /**
         * Reports taps on real links (and form submits) in the top page, so the browser can tell a link the user
         * chose from an ad script or player iframe sending the whole page to another site. Only trusted events count.
         */
        private fun tapJs(report: String) = """
            (function () {
              if (window.top !== window || window.__kanbuTaps) return;
              window.__kanbuTaps = true;
              function report(u) { try { $report; } catch (e) {} }
              document.addEventListener('click', function (e) {
                if (!e.isTrusted || !e.target || !e.target.closest) return;
                var a = e.target.closest('a[href]');
                if (a) report(a.href);
              }, true);
              document.addEventListener('submit', function (e) {
                if (e.isTrusted && e.target && e.target.action) report(e.target.action);
              }, true);
            })();
        """.trimIndent()

        /** How long after a tap on a link to another site a navigation there still counts as the user's. */
        private const val TAP_WINDOW_MS = 4000L

        private const val EXTRA_ANIME = "anime"
        private val EPISODE_IN_URL = Regex("(?i)episode[-_ ]?(\\d{1,4})(?!\\d)")

        /**
         * [animeId]: the show the page is for, so a video played in Kanbu's player can update its progress.
         * [autoPlay]: send the page's video straight to Kanbu's player (Next Episode), whatever the Auto Play setting.
         */
        fun intent(context: Context, url: String, animeId: Int = 0, autoPlay: Boolean = false) =
            Intent(context, BrowserActivity::class.java).putExtra(EXTRA_URL, url).putExtra(EXTRA_ANIME, animeId)
                .putExtra(EXTRA_AUTOPLAY, autoPlay)

        private const val EXTRA_AUTOPLAY = "autoplay"
    }

    private var webView: WebView? = null
    /** Pull down at the top of a page to reload it. */
    private var swipe: SwipeRefreshLayout? = null
    private var customView: View? by mutableStateOf(null)
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var pageUrl by mutableStateOf("")
    private var pageTitle by mutableStateOf("")
    private var loadProgress by mutableIntStateOf(0)
    private var canGoBack by mutableStateOf(false)
    private var blockedCount by mutableIntStateOf(0)
    private var adblock by mutableStateOf(true)
    /** A cross-site popup or redirect that was stopped; the user can still choose to open it. */
    private var blocked by mutableStateOf<Blocked?>(null)

    private var animeId = 0
    private var userAgent = ""
    /** The page's video (HLS playlist, or a plain file), caught as the site's player requests it. */
    private class CaughtVideo(val url: String, val headers: Map<String, String>, val hls: Boolean)
    @Volatile private var caughtVideo: CaughtVideo? = null
    private val caughtSubs = java.util.concurrent.CopyOnWriteArrayList<WebSubtitle>()
    private var videoFound by mutableStateOf(false)
    private var videoBarDismissed by mutableStateOf(false)

    private class Blocked(val url: String, val popup: Boolean, val at: Long = System.currentTimeMillis())
    private class Tap(val site: String, val at: Long)

    /** Last link the user tapped in the top page (main thread only). */
    private var lastTap: Tap? = null
    /** True when the WebView can report link taps; without it, cross-site redirects can't be told apart and are allowed. */
    private var navGuard = false
    /** Older WebViews: taps come through a JS interface, which every frame can see, so only the top page gets this token. */
    private val tapToken = java.util.UUID.randomUUID().toString()
    private var legacyTapJs: String? = null

    private inner class TapBridge {
        @JavascriptInterface
        fun tap(token: String, url: String) { if (token == tapToken) runOnUiThread { onLinkTap(url) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        AdBlocker.init(this)
        adblock = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ADBLOCK, true)
        val start = intent.getStringExtra(EXTRA_URL) ?: return finish()
        animeId = intent.getIntExtra(EXTRA_ANIME, 0)
        forceAutoPlay = intent.getBooleanExtra(EXTRA_AUTOPLAY, false)
        pageUrl = start

        val web = createWebView()
        webView = web
        swipe = SwipeRefreshLayout(this).apply {
            addView(web)
            setColorSchemeColors(0xFF42A5F5.toInt())
            setProgressBackgroundColorSchemeColor(0xFF1E2C42.toInt())
            // Only when the page itself is scrolled to the top, so scrolling back up doesn't reload it.
            setOnChildScrollUpCallback { _, _ -> web.scrollY > 0 || customView != null }
            setOnRefreshListener { web.reload() }
        }
        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(start)

        setContent { KanbuTheme { BrowserScreen(web) } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView?.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        if (!isInPictureInPictureMode) webView?.onPause()
        // Write cookies now (WebView otherwise flushes every ~30s), so a site's sign-in and watched marks survive the app being killed.
        CookieManager.getInstance().flush()
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
    }

    override fun onDestroy() {
        webView?.apply {
            stopLoading()
            (parent as? ViewGroup)?.removeView(this)
            destroy()
        }
        webView = null
        CookieManager.getInstance().flush()
        super.onDestroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView = WebView(this).apply {
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
        setBackgroundColor(android.graphics.Color.BLACK)
        with(settings) {
            javaScriptEnabled = true
            // Sites keep watch history and "watched" ticks in cookies, localStorage and IndexedDB; WebView keeps these on disk between visits.
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            // "Ask For Playback" in the menu: videos wait for a tap instead of starting on their own.
            mediaPlaybackRequiresUserGesture = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ASK_PLAYBACK, false)
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            // Look like plain Chrome: some players refuse a page that announces itself as a WebView.
            userAgentString = userAgentString.replace("; wv", "").replace(Regex("Version/\\S+ "), "")
            userAgent = userAgentString
        }
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(this, true)
        webViewClient = PageClient()
        webChromeClient = ChromeClient()
        setDownloadListener { url, _, _, _, _ -> openExternally(url) }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(this, UNSANDBOX_JS, setOf("*"))
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.addWebMessageListener(this, "kanbuNav", setOf("*")) { _, message, _, isMainFrame, _ ->
                    if (isMainFrame) message.data?.let(::onLinkTap)
                }
                WebViewCompat.addDocumentStartJavaScript(this, tapJs("kanbuNav.postMessage(String(u))"), setOf("*"))
                navGuard = true
                // Streams whose address doesn't say what they are (embedded players, proxies, disguised playlists):
                // the page reports any response that is an HLS playlist, from every frame.
                WebViewCompat.addWebMessageListener(this, "kanbuMedia", setOf("*")) { _, message, _, _, _ ->
                    message.data?.let(::onMediaReport)
                }
                WebViewCompat.addDocumentStartJavaScript(this, MEDIA_HOOK_JS, setOf("*"))
            }
        }
        if (!navGuard) {
            addJavascriptInterface(TapBridge(), "kanbuNavLegacy")
            legacyTapJs = tapJs("kanbuNavLegacy.tap('$tapToken', String(u))")
            navGuard = true
        }
    }

    private fun countBlocked() = runOnUiThread { blockedCount++ }

    private inner class PageClient : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (adblock && !request.isForMainFrame && AdBlocker.isBlocked(request.url.host)) {
                countBlocked()
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
            if (!request.isForMainFrame) catchMedia(request)
            return null
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            return when (uri.scheme?.lowercase()) {
                "http", "https" -> when {
                    // Ad redirects of the whole page (click hijacks, "you won" pages).
                    adblock && AdBlocker.isBlocked(uri.host) -> { countBlocked(); true }
                    // Another site, but the user didn't tap a link there: an ad script or the player iframe moving the page.
                    adblock && navGuard && request.isForMainFrame && !request.isRedirect && !userChose(uri.host) -> {
                        countBlocked()
                        blocked = Blocked(uri.toString(), popup = false)
                        true
                    }
                    else -> false
                }
                "intent" -> { handleIntentUri(view, uri.toString(), request.hasGesture()); true }
                "about", "data", "blob", "javascript" -> false
                else -> {
                    // market:, tg:, mailto: and app links: only when the user tapped something.
                    if (request.hasGesture()) openExternally(uri.toString()) else countBlocked()
                    true
                }
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) view.evaluateJavascript(UNSANDBOX_JS, null)
            pageUrl = url
            blocked = null
            caughtVideo = null
            caughtSubs.clear()
            videoFound = false
            videoBarDismissed = false
            autoOpenScheduled = false
            legacyTapJs?.let { view.evaluateJavascript(it, null) }
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            pageUrl = url
            canGoBack = view.canGoBack()
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) view.evaluateJavascript(UNSANDBOX_JS, null)
            canGoBack = view.canGoBack()
            view.title?.let { pageTitle = it }
            swipe?.isRefreshing = false
            legacyTapJs?.let { view.evaluateJavascript(it, null) }
        }
    }

    private fun handleIntentUri(view: WebView, raw: String, userGesture: Boolean) {
        val parsed = runCatching { Intent.parseUri(raw, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return
        val fallback = parsed.getStringExtra("browser_fallback_url")
        if (fallback != null && !(adblock && AdBlocker.isBlocked(Uri.parse(fallback).host))) {
            view.loadUrl(fallback)
            return
        }
        if (!userGesture) { countBlocked(); return }
        parsed.addCategory(Intent.CATEGORY_BROWSABLE)
        parsed.component = null
        parsed.selector = null
        try { startActivity(parsed) } catch (_: ActivityNotFoundException) { }
    }

    private inner class ChromeClient : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            loadProgress = newProgress
            // The top page's document exists from early in the load; add the tap reporter as soon as it does.
            if (newProgress >= 10) legacyTapJs?.let { view.evaluateJavascript(it, null) }
        }
        override fun onReceivedTitle(view: WebView, title: String?) { title?.let { pageTitle = it } }

        override fun onPermissionRequest(request: PermissionRequest) {
            // DRM (Widevine) for protected video; nothing else (camera, mic) is granted.
            val drm = request.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
            if (drm.isNotEmpty()) request.grant(drm.toTypedArray()) else request.deny()
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (customView != null) { callback.onCustomViewHidden(); return }
            // Watching an episode: the site's fullscreen becomes Kanbu's player instead.
            if (forceAutoPlay && caughtVideo != null) { callback.onCustomViewHidden(); playInKanbu(); return }
            customView = view
            customViewCallback = callback
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }

        override fun onHideCustomView() = exitFullscreen()

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture) { countBlocked(); return false }
            // Catch the popup's first URL in a throwaway WebView, then decide where it goes.
            val probe = WebView(this@BrowserActivity)
            probe.webViewClient = object : WebViewClient() {
                var handled = false
                fun take(url: String) {
                    if (handled) return
                    handled = true
                    onPopup(url)
                    probe.post { probe.destroy() }
                }
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean { take(r.url.toString()); return true }
                override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) { if (url != "about:blank") take(url) }
            }
            (resultMsg.obj as WebView.WebViewTransport).webView = probe
            resultMsg.sendToTarget()
            return true
        }
    }

    private fun onPopup(url: String) {
        val web = webView ?: return
        val host = Uri.parse(url).host
        when {
            adblock && AdBlocker.isBlocked(host) -> countBlocked()
            !adblock || userChose(host) -> web.loadUrl(url)
            else -> { countBlocked(); blocked = Blocked(url, popup = true) }
        }
    }

    /** Same site as the page, or a site whose link the user just tapped. */
    private fun userChose(host: String?): Boolean {
        val site = AdBlocker.site(host)
        if (site == AdBlocker.site(Uri.parse(pageUrl).host)) return true
        val tap = lastTap ?: return false
        return tap.site == site && System.currentTimeMillis() - tap.at < TAP_WINDOW_MS
    }

    private fun onLinkTap(url: String) {
        val site = AdBlocker.site(Uri.parse(url).host)
        if (site.isEmpty()) return
        lastTap = Tap(site, System.currentTimeMillis())
        // The tap report can arrive just after the navigation it caused was stopped: let that one through.
        val b = blocked ?: return
        if (AdBlocker.site(Uri.parse(b.url).host) == site && System.currentTimeMillis() - b.at < TAP_WINDOW_MS) {
            blocked = null
            webView?.loadUrl(b.url)
        }
    }

    private fun exitFullscreen() {
        customView ?: return
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    private fun openExternally(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) { }
    }

    /** Called on WebView's network thread for every sub-resource that isn't blocked. */
    private fun catchMedia(request: WebResourceRequest) {
        val url = request.url
        // Proxied media ("https://proxy/fetch?url=https://cdn/…/master.m3u8") is judged by the address it wraps.
        val path = mediaPath(url) ?: return
        val headers = request.requestHeaders.filterKeys { k ->
            !k.equals("Range", true) && !k.equals("Accept-Encoding", true) && !k.equals("Accept", true)
        }
        when {
            path.endsWith(".m3u8") -> {
                // The first playlist is the master one; the quality playlists it lists come after.
                if (caughtVideo?.hls != true) offerVideo(CaughtVideo(url.toString(), headers, hls = true))
            }
            path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".mkv") -> {
                if (caughtVideo == null) offerVideo(CaughtVideo(url.toString(), headers, hls = false))
            }
            path.endsWith(".vtt") || path.endsWith(".srt") || path.endsWith(".ass") -> {
                // Seek-bar thumbnails come as .vtt too.
                if (listOf("thumb", "sprite", "preview", "storyboard").any { it in path }) return
                if (caughtSubs.none { it.url == url.toString() }) {
                    caughtSubs.add(WebSubtitle(url.toString(), if (caughtSubs.isEmpty()) "Site subtitles" else "Site subtitles ${caughtSubs.size + 1}"))
                }
            }
        }
    }

    private fun mediaPath(url: Uri): String? {
        val own = url.path?.lowercase() ?: return null
        if (MEDIA_EXT.any { own.endsWith(it) }) return own
        val inner = PROXY_PARAMS.firstNotNullOfOrNull { p -> runCatching { url.getQueryParameter(p) }.getOrNull() }
            ?.let { runCatching { Uri.parse(it).path?.lowercase() }.getOrNull() }
        return inner?.takeIf { p -> MEDIA_EXT.any { p.endsWith(it) } } ?: own
    }

    /** A playlist the page loaded, found by its contents: {"u": playlist URL, "r": the frame it was loaded from}. */
    private fun onMediaReport(json: String) {
        val o = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return
        val url = o.optString("u").takeIf { it.startsWith("http") } ?: return
        if (caughtVideo?.hls == true) return
        val referer = o.optString("r").takeIf { it.startsWith("http") }
        val headers = buildMap {
            referer?.let {
                put("Referer", it)
                Uri.parse(it).let { r -> put("Origin", "${r.scheme}://${r.host}") }
            }
        }
        offerVideo(CaughtVideo(url, headers, hls = true))
    }

    private fun offerVideo(video: CaughtVideo) {
        caughtVideo = video
        runOnUiThread {
            videoFound = true
            // "Auto Play in Kanbu" on: no bar to tap, the video goes straight to Kanbu's player (once per page).
            if ((autoPlayInKanbu || forceAutoPlay) && !autoOpenScheduled) {
                autoOpenScheduled = true
                val page = pageUrl
                window.decorView.postDelayed({ if (pageUrl == page && caughtVideo != null && !isFinishing) playInKanbu() }, AUTO_OPEN_DELAY_MS)
            }
        }
    }

    private var autoOpenScheduled = false
    /** Opened by Next Episode: the first video found goes to Kanbu's player. */
    private var forceAutoPlay = false
    private val autoPlayInKanbu: Boolean get() = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_AUTO_KANBU, false)

    /** Opens the caught video in Kanbu's player; closing the player comes back to this page. */
    private fun playInKanbu() {
        val video = caughtVideo ?: return
        val headers = video.headers.toMutableMap()
        headers["User-Agent"] = userAgent
        CookieManager.getInstance().getCookie(video.url)?.let { headers["Cookie"] = it }
        val episode = EPISODE_IN_URL.find(pageUrl)?.groupValues?.get(1)?.toIntOrNull()
            ?: EPISODE_IN_URL.find(pageTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val id = WebStreams.put(WebStream(video.url, headers, caughtSubs.toList(), pageUrl, pageTitle.ifBlank { "Video" }, video.hls))
        startActivity(
            Intent(this, com.ricky.kanbu.MainActivity::class.java)
                .putExtra(WebStreams.EXTRA_ID, id)
                .putExtra(WebStreams.EXTRA_ANIME, animeId)
                .putExtra(WebStreams.EXTRA_EPISODE, episode)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }

    private fun clearCache(web: WebView) {
        web.clearCache(true)
        Toast.makeText(this, "Cache cleared", Toast.LENGTH_SHORT).show()
    }

    /** Forgets the back/forward pages of this browser; the current page stays open. Sites' own watch history is kept. */
    private fun clearHistory(web: WebView) {
        web.clearHistory()
        canGoBack = false
        Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show()
    }

    @Composable
    private fun BrowserMenu(web: WebView) {
        var open by remember { mutableStateOf(false) }
        var askPlayback by remember { mutableStateOf(getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ASK_PLAYBACK, false)) }
        var autoKanbu by remember { mutableStateOf(autoPlayInKanbu) }
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Kanbu.Text) }
        if (!open) return
        val items = buildList {
            if (videoFound) add(OptionItem(Icons.Filled.PlayCircle, "Play Video in Kanbu", accent = true, gapAfter = true) { playInKanbu() })
            add(OptionItem(Icons.Filled.Refresh, "Refresh") { web.reload() })
            add(OptionItem(Icons.Filled.ArrowUpward, "Scroll To Top") { web.evaluateJavascript("window.scrollTo(0,0)", null); web.scrollTo(0, 0) })
            add(OptionItem(Icons.AutoMirrored.Filled.ArrowBack, "Navigate Back") { if (web.canGoBack()) web.goBack() })
            add(OptionItem(Icons.AutoMirrored.Filled.ArrowForward, "Navigate Forward") { if (web.canGoForward()) web.goForward() })
            add(OptionItem(Icons.Filled.ContentCopy, "Copy to Clipboard") { copyUrl() })
            add(OptionItem(Icons.Filled.Share, "Share Url") { shareUrl() })
            add(OptionItem(Icons.Filled.Public, "Open in Browser", gapAfter = true) { openExternally(pageUrl) })
            add(OptionItem(Icons.Outlined.DeleteSweep, "Clear Cache") { clearCache(web) })
            if (canGoBack) add(OptionItem(Icons.Filled.History, "Clear History") { clearHistory(web) })
        }
        OptionsSheetWindow(items, onDismiss = { open = false }, footer = {
            OptionsSheetRow(null, "Auto Play in Kanbu", "Open detected videos in Kanbu's player", onClick = {
                autoKanbu = !autoKanbu
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_AUTO_KANBU, autoKanbu).apply()
                if (autoKanbu && videoFound) { open = false; playInKanbu() }
            }) { KanbuToggle(autoKanbu, onCheckedChange = null) }
            OptionsSheetRow(null, "Ask For Playback", "Don't start videos automatically", onClick = {
                askPlayback = !askPlayback
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ASK_PLAYBACK, askPlayback).apply()
                web.settings.mediaPlaybackRequiresUserGesture = askPlayback
            }) { KanbuToggle(askPlayback, onCheckedChange = null) }
            OptionsSheetRow(Icons.Filled.Close, "Close Browser", onClick = { open = false; finish() })
        })
    }

    private fun copyUrl() {
        (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("URL", pageUrl))
        Toast.makeText(this, "Link copied", Toast.LENGTH_SHORT).show()
    }

    private fun shareUrl() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pageUrl)
        runCatching { startActivity(Intent.createChooser(send, "Share")) }
    }

    @Composable
    private fun MenuItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
        val tint = if (enabled) Kanbu.Text else Kanbu.TextDim.copy(alpha = 0.4f)
        DropdownMenuItem(
            text = { Text(label, color = tint) },
            leadingIcon = { Icon(icon, null, tint = tint) },
            enabled = enabled,
            onClick = onClick,
        )
    }

    private fun toggleAdblock(web: WebView) {
        adblock = !adblock
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ADBLOCK, adblock).apply()
        blockedCount = 0
        web.reload()
    }

    @Composable
    private fun BrowserScreen(web: WebView) {
        BackHandler {
            when {
                customView != null -> exitFullscreen()
                web.canGoBack() -> web.goBack()
                else -> finish()
            }
        }
        Box(Modifier.fillMaxSize().background(Kanbu.Background)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Toolbar(web)
                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = Kanbu.Accent,
                        trackColor = Kanbu.Background,
                    )
                }
                blocked?.let { BlockedNotice(it, web) }
                if (videoFound && !videoBarDismissed && !autoPlayInKanbu) VideoFoundBar()
                AndroidView(factory = { swipe!! }, modifier = Modifier.fillMaxWidth().weight(1f))
            }
            customView?.let { v ->
                AndroidView(factory = { v }, modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black))
            }
        }
    }

    @Composable
    private fun Toolbar(web: WebView) {
        val host = Uri.parse(pageUrl).host.orEmpty().removePrefix("www.")
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { finish() }) { Icon(Icons.Filled.Close, "Close", tint = Kanbu.Text) }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(pageTitle.ifBlank { host }, color = Kanbu.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pageUrl.startsWith("https://")) Icon(Icons.Filled.Lock, null, tint = Kanbu.TextDim, modifier = Modifier.size(11.dp).padding(end = 2.dp))
                    Text(host, color = Kanbu.TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = { toggleAdblock(web) }) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (adblock) Icons.Filled.Shield else Icons.Outlined.Shield,
                        if (adblock) "Ad blocking on" else "Ad blocking off",
                        tint = if (adblock) Kanbu.Green else Kanbu.TextDim,
                    )
                    if (adblock && blockedCount > 0) {
                        Text(
                            if (blockedCount > 99) "99+" else blockedCount.toString(),
                            color = androidx.compose.ui.graphics.Color.Black,
                            fontSize = 8.sp,
                        )
                    }
                }
            }
            IconButton(onClick = { web.reload() }) { Icon(Icons.Filled.Refresh, "Reload", tint = Kanbu.Text) }
            BrowserMenu(web)
        }
    }

    @Composable
    private fun VideoFoundBar() {
        // Hard to miss: a raised blue card with a pulsing play icon and a solid button.
        val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "video-found")
        val scale by pulse.animateFloat(
            1f, 1.18f,
            androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "pulse",
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                .shadow(10.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Kanbu.Accent, Color(0xFF1565C0))))
                .clickable { playInKanbu() }
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.PlayCircle, null, tint = Color.White, modifier = Modifier.size(30.dp).graphicsLayer { scaleX = scale; scaleY = scale })
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Video detected", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("Watch it in Kanbu's player, ad-free", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, maxLines = 1)
            }
            Text(
                "PLAY", color = Kanbu.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White).clickable { playInKanbu() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            IconButton(onClick = { videoBarDismissed = true }) { Icon(Icons.Filled.Close, "Dismiss", tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
    }

    @Composable
    private fun BlockedNotice(b: Blocked, web: WebView) {
        Row(
            Modifier.fillMaxWidth().background(Kanbu.Card).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Blocked a ${if (b.popup) "popup" else "redirect"} to ${Uri.parse(b.url).host.orEmpty().removePrefix("www.")}",
                color = Kanbu.TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { blocked = null; web.loadUrl(b.url) }) { Text("Open", color = Kanbu.Accent) }
            IconButton(onClick = { blocked = null }) { Icon(Icons.Filled.Close, "Dismiss", tint = Kanbu.TextDim, modifier = Modifier.size(18.dp)) }
        }
    }
}
