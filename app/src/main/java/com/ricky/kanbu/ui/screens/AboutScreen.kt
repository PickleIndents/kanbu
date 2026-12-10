package com.ricky.kanbu.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.BuildConfig
import com.ricky.kanbu.ui.browser.AdBlocker
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.theme.Kanbu

private const val REPO = "https://github.com/PickleIndents/kanbu"

/** App info and links, opened from the side menu. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("About", onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            AboutRow("Copy Device Info", "Share this when making a bug report") { copyDeviceInfo(context) }
            AboutRow("Report a Bug", "Open an issue on GitHub") { openLink(context, "$REPO/issues/new") }
            AboutRow("GitHub", REPO) { openLink(context, REPO) }
            AboutRow("Subreddit", "r/Kanbu") { openLink(context, "https://www.reddit.com/r/Kanbu") }
            AboutRow("Releases", "Changelog and APK downloads") { openLink(context, "$REPO/releases") }
            AboutRow(
                "Support Kanbu",
                "If you'd like to support Kanbu, star it on GitHub or share it with other anime fans.",
            ) { openLink(context, REPO) }
            AboutRow(
                "Credits",
                "Anime data from AniList, with Jikan and MyAnimeList as backups; your list syncs with MyAnimeList. " +
                    "Look inspired by AnYme; notes and favourites inspired by its Kanon server. " +
                    "Font: Google Sans (SIL Open Font License 1.1).",
            )
            AboutRow("Version: ${BuildConfig.VERSION_NAME}", "AdBlocker: ${AdBlocker.ruleCount} hosts blocked")
            Column(Modifier.padding(start = 56.dp, end = 20.dp, top = 2.dp, bottom = 8.dp)) { CheckForUpdatesButton() }
            AboutRow("Open Android Settings", "Kanbu's app info, permissions and storage") {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                }
            }
        }
    }
}

@Composable
private fun AboutRow(title: String, subtitle: String? = null, onClick: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(start = 56.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) Text(subtitle, color = Kanbu.TextDim, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

private fun openLink(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun copyDeviceInfo(context: Context) {
    val info = buildString {
        appendLine("Kanbu ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        append("AdBlocker: ${AdBlocker.ruleCount} hosts")
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Kanbu device info", info))
    Toast.makeText(context, "Device info copied", Toast.LENGTH_SHORT).show()
}
