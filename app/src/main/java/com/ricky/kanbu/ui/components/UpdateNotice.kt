package com.ricky.kanbu.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.update.AppUpdate
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

/**
 * Checks for a new Kanbu release each time the app opens and offers to install it, once the opening animation is over
 * ([introDone]). The check itself runs meanwhile, so there's no extra wait.
 * Never over a video ([watching]): it waits until the player is closed.
 */
@Composable
fun UpdateNotice(introDone: Boolean, watching: Boolean) {
    val context = LocalContext.current
    val updater = remember { context.appContainer().updater }
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    // Once per app start (not again on a screen rotation), with no time limit: a release that came out minutes ago still shows.
    LaunchedEffect(Unit) {
        if (com.ricky.kanbu.data.update.AppUpdater.checkedThisLaunch) return@LaunchedEffect
        com.ricky.kanbu.data.update.AppUpdater.checkedThisLaunch = true
        update = updater.check(minIntervalMs = 0)
    }
    // The animation fades out after it's done; let it finish.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(introDone) {
        if (introDone) { kotlinx.coroutines.delay(INTRO_FADE_MS); ready = true }
    }
    if (ready && !watching) update?.let { UpdateDialog(it, onClose = { update = null }) }
}

private const val INTRO_FADE_MS = 400L

@Composable
fun UpdateDialog(update: AppUpdate, onClose: () -> Unit) {
    val context = LocalContext.current
    val updater = remember { context.appContainer().updater }
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }   // null = not downloading
    var needsPermission by remember { mutableStateOf(false) }

    fun openPage() = context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.pageUrl)))

    fun startUpdate() {
        if (update.apkUrl == null) { openPage(); onClose(); return }
        if (!updater.canInstall()) {
            needsPermission = true
            context.startActivity(updater.installPermissionIntent())
            return
        }
        needsPermission = false
        progress = 0f
        scope.launch {
            runCatching { updater.download(update) { p -> progress = p } }
                .onSuccess { apk -> context.startActivity(updater.installIntent(apk)); onClose() }
                .onFailure {
                    progress = null
                    Toast.makeText(context, "Couldn't download the update. Opening the release page.", Toast.LENGTH_LONG).show()
                    openPage()
                }
        }
    }

    val downloading = progress != null
    val notes = remember(update) { noteLines(update.notes) }
    Dialog(onDismissRequest = { if (!downloading) onClose() }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KanbuMark(32.dp)
                Spacer(Modifier.width(12.dp))
                Text("Kanbu ${update.versionName} is available", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
            if (notes.isEmpty()) Text("A new version is ready to install.", color = Kanbu.Text, fontSize = 16.sp)
            else Column(
                Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                notes.forEach { note ->
                    Row {
                        Text("•", color = Kanbu.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(note, color = Kanbu.Text, fontSize = 16.sp)
                    }
                }
            }
            if (needsPermission) {
                Spacer(Modifier.height(12.dp))
                Text("Allow Kanbu to install apps, then come back and tap Update again.", color = Kanbu.Accent, fontSize = 15.sp)
            }
            progress?.let { p ->
                Spacer(Modifier.height(16.dp))
                if (p < 0f) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Kanbu.Accent)
                else LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = Kanbu.Accent)
            }
            Spacer(Modifier.height(20.dp))
            UpdateButton(if (downloading) "DOWNLOADING" else "UPDATE", Kanbu.Primary, Modifier.fillMaxWidth(), enabled = !downloading, onClick = ::startUpdate)
            if (!downloading) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UpdateButton("LATER", Kanbu.Secondary, Modifier.weight(1f), onClick = onClose)
                UpdateButton("SKIP VERSION", Kanbu.Secondary, Modifier.weight(1.4f)) { updater.skip(update); onClose() }
            }
        }
    }
}

/** The app's solid button (Watch, +1, Check for updates): square-ish, bold capitals. */
@Composable
private fun UpdateButton(label: String, color: Color, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Button(
        onClick = { haptics.confirm(); onClick() },
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(4.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = Color.White,
            disabledContainerColor = color.copy(alpha = 0.6f), disabledContentColor = Color.White,
        ),
    ) { Text(label, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontSize = 15.sp, maxLines = 1) }
}

/** One entry per line of the release notes, without Markdown marks or GitHub's own "Full Changelog" link. */
private fun noteLines(notes: String): List<String> = notes.lines()
    .map { it.trim().trimStart('-', '*', '•', '#', '+').replace("**", "").replace("`", "").trim() }
    .filter { it.isNotEmpty() && !it.startsWith("Full Changelog") }
