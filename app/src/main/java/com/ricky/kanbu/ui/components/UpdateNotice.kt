package com.ricky.kanbu.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.update.AppUpdate
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

/** Checks for a new Kanbu release each time the app opens and offers to install it. */
@Composable
fun UpdateNotice() {
    val context = LocalContext.current
    val updater = remember { context.appContainer().updater }
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    // Once per app start (not again on a screen rotation), with no time limit: a release that came out minutes ago still shows.
    LaunchedEffect(Unit) {
        if (com.ricky.kanbu.data.update.AppUpdater.checkedThisLaunch) return@LaunchedEffect
        com.ricky.kanbu.data.update.AppUpdater.checkedThisLaunch = true
        update = updater.check(minIntervalMs = 0)
    }
    update?.let { UpdateDialog(it, onClose = { update = null }) }
}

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
    AlertDialog(
        onDismissRequest = { if (!downloading) onClose() },
        containerColor = Kanbu.Card,
        title = { Text("Kanbu ${update.versionName} is available", color = Color.White) },
        text = {
            Column {
                if (update.notes.isNotEmpty()) {
                    Text(
                        update.notes,
                        color = Kanbu.Text,
                        modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                    )
                } else {
                    Text("A new version is ready to install.", color = Kanbu.Text)
                }
                if (needsPermission) {
                    Spacer(Modifier.height(12.dp))
                    Text("Allow Kanbu to install apps, then come back and tap Update again.", color = Kanbu.Accent)
                }
                progress?.let { p ->
                    Spacer(Modifier.height(16.dp))
                    if (p < 0f) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Kanbu.Accent)
                    else LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = Kanbu.Accent)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::startUpdate, enabled = !downloading) {
                Text(if (downloading) "Downloading…" else "Update", color = Kanbu.Accent)
            }
        },
        dismissButton = {
            if (!downloading) {
                Column {
                    TextButton(onClick = onClose) { Text("Later", color = Kanbu.TextDim) }
                    TextButton(onClick = { updater.skip(update); onClose() }) { Text("Skip this version", color = Kanbu.TextDim) }
                }
            }
        },
    )
}
