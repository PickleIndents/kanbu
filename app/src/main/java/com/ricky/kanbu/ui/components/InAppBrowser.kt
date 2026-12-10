package com.ricky.kanbu.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.ricky.kanbu.ui.browser.BrowserActivity

/**
 * Opens the in-app browser (WebView with ad blocking); falls back to the default browser.
 * [animeId]: the show the page is for, so a video played from it in Kanbu's player updates that show's progress.
 * [autoPlay]: watching an episode: the page's video plays in Kanbu's player, like debrid episodes do.
 */
fun openInAppBrowser(context: Context, url: String, animeId: Int = 0, autoPlay: Boolean = false) {
    runCatching { context.startActivity(BrowserActivity.intent(context, url, animeId, autoPlay)) }
        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
}
