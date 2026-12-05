package com.ricky.kanbu.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Opens [url] in the in-app browser (a Chrome Custom Tab styled like Kanbu): it slides over the app,
 * keeps the navy toolbar, and Back returns to the anime page. Custom Tabs run on the phone's browser
 * engine, so streaming sites' protected video (Netflix, Crunchyroll...) plays like it does in Chrome.
 * If no browser supports Custom Tabs, the link opens in the default browser instead.
 */
fun openInAppBrowser(context: Context, url: String) {
    val uri = Uri.parse(url)
    val colors = CustomTabColorSchemeParams.Builder()
        .setToolbarColor(0xFF111A29.toInt())
        .setNavigationBarColor(0xFF111A29.toInt())
        .build()
    val tab = CustomTabsIntent.Builder()
        .setDefaultColorSchemeParams(colors)
        .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
        .setShowTitle(true)
        .setUrlBarHidingEnabled(true)
        .setShareState(CustomTabsIntent.SHARE_STATE_ON)
        .build()
    runCatching { tab.launchUrl(context, uri) }
        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } }
}
