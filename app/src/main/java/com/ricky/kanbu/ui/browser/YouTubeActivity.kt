package com.ricky.kanbu.ui.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ricky.kanbu.data.youtubeId
import java.io.ByteArrayInputStream

/**
 * Plays a YouTube video full screen inside Kanbu, in YouTube's own embedded player (the way YouTube lets
 * other apps show its videos). Landscape, no system bars; back returns to where it was opened. Pauses with the app.
 * The browser's ad blocker runs here too: requests to ad hosts get an empty answer.
 */
class YouTubeActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_ID = "youtube_id"

        /** An intent for [url] when it's a YouTube video, else null (open it some other way). */
        fun intent(context: Context, url: String): Intent? =
            youtubeId(url)?.let { Intent(context, YouTubeActivity::class.java).putExtra(EXTRA_ID, it) }
    }

    private var web: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID)?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return finish()
        AdBlocker.init(this)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.decorView.setBackgroundColor(Color.BLACK)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val view = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    if (!request.isForMainFrame && AdBlocker.isBlocked(request.url.host)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return null
                }

                // Taps on the YouTube logo or "Watch on YouTube" go to the YouTube app or browser, not into this screen.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.hasGesture()) return false
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                    return true
                }
            }
        }
        web = view
        setContentView(FrameLayout(this).apply { setBackgroundColor(Color.BLACK); addView(view) })
        // YouTube's embed needs to know which page it's on (no page means "Error 153"), hence the base URL.
        view.loadDataWithBaseURL("https://kanbu.app/", playerHtml(id), "text/html", "utf-8", null)
    }

    private fun playerHtml(id: String) = """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{position:fixed;inset:0;width:100%;height:100%;border:0}</style>
        </head><body>
        <iframe src="https://www.youtube.com/embed/$id?autoplay=1&playsinline=1&rel=0&fs=0&modestbranding=1&origin=${Uri.encode("https://kanbu.app")}"
          allow="autoplay; encrypted-media; picture-in-picture" referrerpolicy="strict-origin-when-cross-origin"></iframe>
        </body></html>
    """.trimIndent()

    override fun onPause() {
        super.onPause()
        web?.onPause()
    }

    override fun onResume() {
        super.onResume()
        web?.onResume()
    }

    override fun onDestroy() {
        web?.apply { (parent as? ViewGroup)?.removeView(this); destroy() }
        web = null
        super.onDestroy()
    }
}
