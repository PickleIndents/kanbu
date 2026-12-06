package com.ricky.kanbu.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.ricky.kanbu.ui.browser.BrowserActivity

/**
 * Opens the in-app browser (WebView with ad blocking); falls back to the default browser.
 * [animeId]: the show the page is for, so a video played from it in Kanbu's player updates that show's progress.
 */
fun openInAppBrowser(context: Context, url: String, animeId: Int = 0) {
    runCatching { context.startActivity(BrowserActivity.intent(context, url, animeId)) }
        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
}
