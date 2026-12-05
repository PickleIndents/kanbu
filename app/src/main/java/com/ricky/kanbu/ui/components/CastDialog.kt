package com.ricky.kanbu.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.ricky.kanbu.ui.theme.Kanbu

/** The casting apps AnYme offered, with their Play Store package names (from AnYme's own code). */
data class CastApp(val name: String, val pkg: String, val tint: Color)

val CAST_APPS = listOf(
    CastApp("AllCast", "com.koushikdutta.cast", Color(0xFFE0533C)),
    CastApp("All Screen", "com.toxic.apps.chrome", Color(0xFF1E88E5)),
    CastApp("LocalCast", "de.stefanpledl.localcast", Color(0xFF26A69A)),
    CastApp("Web Video Cast", "com.instantbits.cast.webvideo", Color(0xFFF59E0B)),
    CastApp("BubbleUPnP", "com.bubblesoft.android.bubbleupnp", Color(0xFFF4B400)),
    CastApp("Yatse", "org.leetzone.android.yatsewidgetfree", Color(0xFF1DB9A4)),
)

fun isInstalled(context: Context, pkg: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

/**
 * Opens [app]: hands it [url] when given (browser-style casting apps open the page and cast its video),
 * otherwise just starts it. Not installed: opens its Play Store page.
 */
fun launchCastApp(context: Context, app: CastApp, url: String?) {
    if (!isInstalled(context, app.pkg)) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${app.pkg}")))
        } catch (e: ActivityNotFoundException) {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${app.pkg}")))
        }
        return
    }
    if (url != null) {
        val handled = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(app.pkg))
        }.isSuccess
        if (handled) return
    }
    context.packageManager.getLaunchIntentForPackage(app.pkg)?.let { context.startActivity(it) }
}

/** AnYme's "Choose your casting app" dialog. */
@Composable
fun CastAppDialog(onPick: (CastApp, remember: Boolean) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var rememberChoice by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Background)
                .verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
        ) {
            Text(
                "Choose your casting app",
                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().clickable { rememberChoice = !rememberChoice }.padding(start = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(rememberChoice, { rememberChoice = it }, colors = CheckboxDefaults.colors(checkedColor = Kanbu.Accent, checkmarkColor = Kanbu.Background, uncheckedColor = Kanbu.TextDim))
                Text("Remember Casting App", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CAST_APPS.forEach { app ->
                    val installed = remember(app.pkg) { isInstalled(context, app.pkg) }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card)
                            .clickable { onPick(app, rememberChoice && installed) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // The app's own icon when it's on the phone; otherwise a plain tile.
                        if (installed) {
                            val icon = remember(app.pkg) { runCatching { context.packageManager.getApplicationIcon(app.pkg) }.getOrNull() }
                            AsyncImage(icon, app.name, modifier = Modifier.size(52.dp))
                        } else {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(app.tint), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Cast, null, tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(app.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (installed) "(installed)" else "(click to install app)",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(64.dp))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
