package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.border
import com.ricky.kanbu.ui.components.KanbuToggle
import com.ricky.kanbu.data.TitleLanguage
import androidx.compose.foundation.clickable
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.RadioButton
import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.BuildConfig
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.mal.MalAuth
import com.ricky.kanbu.data.sync.BackgroundSync
import com.ricky.kanbu.ui.components.AccentButton
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.data.alerts.EpisodeAlerts
import android.os.Build
import android.provider.Settings
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen(onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val loggedIn by app.auth.loggedIn.collectAsState()
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    var username by remember { mutableStateOf(app.auth.username) }
    var avatar by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }

    LaunchedEffect(loggedIn) {
        if (loggedIn) runCatching { app.mal.me() }.onSuccess {
            username = it.name
            avatar = it.picture
            app.auth.username = it.name
            app.auth.avatarUrl = it.picture
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        KanbuTopBar("Settings", onBack = onBack)
        TitlesPanel()

        Panel {
            Text("MyAnimeList", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(8.dp))
            when {
                !app.auth.isConfigured -> {
                    Text(
                        "Sign-in isn't set up in this build. Register an app at myanimelist.net/apiconfig " +
                            "(type: Android, redirect URL below), put the Client ID in local.properties as mal.clientId, and rebuild.",
                        color = Kanbu.TextDim, fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(MalAuth.REDIRECT_URI, fontFamily = FontFamily.Monospace, color = Kanbu.Accent, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Until then your list, notes and favourites are kept on this phone only.", color = Kanbu.TextDim, fontSize = 14.sp)
                }
                !loggedIn -> {
                    Text("Sign in to bring in your MyAnimeList list and keep it in sync.", color = Kanbu.TextDim, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    AccentButton("Sign in with MyAnimeList", onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, app.auth.startLogin()))
                    })
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            avatar, null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(Kanbu.CardRaised),
                        )
                        Spacer(Modifier.size(12.dp))
                        Column {
                            Text(username ?: "Signed in", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                            Text("Syncs automatically, also every ${BackgroundSync.INTERVAL_HOURS} hours in the background", color = Kanbu.TextDim, fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentButton(if (syncing) "Syncing…" else "Sync now", onClick = {
                            if (syncing) return@AccentButton
                            syncing = true
                            scope.launch {
                                val result = app.library.sync()
                                app.sync.syncNow()
                                syncing = false
                                Toast.makeText(context, result.fold({ "Synced $it shows" }, { it.message ?: "Sync failed" }), Toast.LENGTH_SHORT).show()
                            }
                        })
                        TextButton(onClick = {
                            scope.launch {
                                app.sync.onMalSignOut()
                                app.auth.logout()
                                username = null
                                avatar = null
                            }
                        }) {
                            Text("Sign out", color = Kanbu.Reddish)
                        }
                    }
                }
            }
        }

        AniListPanel()
        if (loggedIn) CloudSyncPanel()
        AppearancePanel()
        NotificationsPanel()
        DebridPanel()
        StoragePanel()

        Panel {
            Text("Your list", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(8.dp))
            ListStatus.entries.forEach { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(10.dp).clip(CircleShape).background(Kanbu.statusColor(s)))
                    Spacer(Modifier.size(10.dp))
                    Text(s.label, color = Kanbu.Text, modifier = Modifier.weight(1f))
                    Text(library.count { it.status == s.key }.toString(), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            val episodes = library.sumOf { it.watched }
            Spacer(Modifier.height(6.dp))
            Text("$episodes episodes watched", color = Kanbu.TextDim, fontSize = 13.sp)
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
internal fun CheckForUpdatesButton() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val updater = androidx.compose.runtime.remember { context.appContainer().updater }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var checking by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var found by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.ricky.kanbu.data.update.AppUpdate?>(null) }
    // Same look as the app's other solid buttons (Watch, +1): blue, square-ish, bold caps.
    androidx.compose.material3.Button(
        enabled = !checking,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(4.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = Kanbu.Primary, contentColor = Color.White,
            disabledContainerColor = Kanbu.Primary.copy(alpha = 0.6f), disabledContentColor = Color.White,
        ),
        onClick = {
        checking = true
        scope.launch {
            val update = updater.check(force = true)
            checking = false
            if (update != null) found = update
            else android.widget.Toast.makeText(context, "Kanbu is up to date", android.widget.Toast.LENGTH_SHORT).show()
        }
    }) {
        if (checking) {
            androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(if (checking) "CHECKING" else "CHECK FOR UPDATES", fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, fontSize = 15.sp)
    }
    found?.let { com.ricky.kanbu.ui.components.UpdateDialog(it, onClose = { found = null }) }
}

/** Notes and favourites sync through the kanbu-sync server. */
@Composable
private fun CloudSyncPanel() {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val state by app.sync.state.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val result = app.sync.export().mapCatching { jsonText ->
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(jsonText.toByteArray()) }
                        ?: throw IllegalStateException("Couldn't write the file")
                }
            }
            busy = false
            Toast.makeText(context, result.fold({ "Exported your notes and favourites" }, { it.message ?: "Export failed" }), Toast.LENGTH_SHORT).show()
        }
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sync notes and favourites", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text("Across your devices, signed in with MyAnimeList", color = Kanbu.TextDim, fontSize = 13.sp)
            }
            KanbuToggle(
                checked = state.enabled,
                onCheckedChange = { app.sync.setEnabled(it) },
            )
        }
        Spacer(Modifier.height(8.dp))
        val status = when {
            !state.enabled -> "Off. Notes and favourites stay on this phone."
            state.running -> "Syncing…"
            state.error != null -> "Last sync failed: ${state.error}"
            state.lastSyncAt > 0 -> "Last synced ${DateUtils.getRelativeTimeSpanString(state.lastSyncAt)}"
            else -> "Not synced yet"
        }
        Text(status, color = if (state.error != null && state.enabled) Kanbu.Reddish else Kanbu.TextDim, fontSize = 13.sp)

        if (state.enabled) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { scope.launch { app.sync.syncNow() } }, enabled = !state.running) {
                    Text("Sync now", color = Kanbu.Accent)
                }
                TextButton(onClick = { exportLauncher.launch("kanbu-export.json") }, enabled = !busy) {
                    Text("Export my data", color = Kanbu.Accent)
                }
            }
            TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                Text("Delete my cloud data", color = Kanbu.Reddish)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Kanbu.Card,
            title = { Text("Delete your cloud data?", color = Color.White) },
            text = {
                Text(
                    "This permanently removes your notes, favourites and signed-in devices from the sync server, and turns sync off. " +
                        "Your notes and favourites on this phone stay. This can't be undone.",
                    color = Kanbu.Text,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        busy = true
                        val result = app.sync.deleteCloudData()
                        busy = false
                        Toast.makeText(context, result.fold({ "Cloud data deleted. Sync is off." }, { it.message ?: "Couldn't delete" }), Toast.LENGTH_LONG).show()
                    }
                }) { Text("Delete", color = Kanbu.Reddish) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Kanbu.TextDim) } },
        )
    }
}

/** Saved anime data and cover images: how much space they take, and a way to clear them. */
@OptIn(coil.annotation.ExperimentalCoilApi::class)
@Composable
private fun StoragePanel() {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    var bytes by remember { mutableStateOf<Long?>(null) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(refresh) {
        val images = withContext(Dispatchers.IO) { coil.Coil.imageLoader(context).diskCache?.size ?: 0L }
        bytes = app.catalog.cache.sizeBytes() + images
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Cache", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "Saved anime data and covers, so pages open fast and work offline." +
                        (bytes?.let { " Using ${android.text.format.Formatter.formatShortFileSize(context, it)}." } ?: ""),
                    color = Kanbu.TextDim, fontSize = 13.sp,
                )
            }
            TextButton(onClick = {
                scope.launch {
                    app.catalog.cache.clear()
                    withContext(Dispatchers.IO) {
                        coil.Coil.imageLoader(context).let { it.memoryCache?.clear(); it.diskCache?.clear() }
                    }
                    refresh++
                    Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Clear", color = Kanbu.Accent) }
        }
    }
}

@Composable
private fun AppearancePanel() {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val oled by app.settings.oledTheme.collectAsState()
    val listView by app.settings.listView.collectAsState()
    Panel {
        Text("Collection layout", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text("How anime show on Home, Discover lists, search and other collection pages", color = Kanbu.TextDim, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "Grid", true to "List").forEach { (list, label) ->
                val on = list == listView
                Text(
                    label, color = if (on) Color.White else Kanbu.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                        .background(if (on) Kanbu.Accent.copy(alpha = 0.3f) else Kanbu.CardRaised)
                        .border(if (on) 2.dp else 0.dp, if (on) Kanbu.Accent else Color.Transparent, RoundedCornerShape(6.dp))
                        .clickable { app.settings.setListView(list) }
                        .padding(vertical = 10.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("OLED theme", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text("Pure black background, easier on OLED screens and battery", color = Kanbu.TextDim, fontSize = 13.sp)
            }
            KanbuToggle(
                checked = oled,
                onCheckedChange = { app.settings.setOledTheme(it) },
            )
        }
    }
}

@Composable
private fun TitlesPanel() {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val current by app.settings.titleLanguage.collectAsState()
    Panel {
        Text("Title Language", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text("Shown everywhere in the app. Tap ▼ next to a title to see and copy the others.", color = Kanbu.TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        // Switcher: one tap picks the language; the example under it shows what titles will look like.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitleLanguage.entries.forEach { lang ->
                val on = lang == current
                Text(
                    lang.label, color = if (on) Color.White else Kanbu.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 1,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                        .background(if (on) Kanbu.Accent.copy(alpha = 0.3f) else Kanbu.CardRaised)
                        .border(if (on) 2.dp else 0.dp, if (on) Kanbu.Accent else Color.Transparent, RoundedCornerShape(6.dp))
                        .clickable { app.settings.setTitleLanguage(lang) }
                        .padding(vertical = 10.dp),
                )
            }
        }
        Text(current.example, color = Kanbu.TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        Text(
            "If a show has no English or Japanese title, its romaji title is shown.",
            color = Kanbu.TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** EpisodeAlerts runs in the background worker, signed in or not. */
@Composable
private fun NotificationsPanel() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(EpisodeAlerts.isEnabled(context)) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("New episode notifications", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text("For shows you're watching or planning, and any show you ring the bell on", color = Kanbu.TextDim, fontSize = 13.sp)
            }
            KanbuToggle(
                checked = enabled,
                onCheckedChange = { on ->
                    enabled = on
                    EpisodeAlerts.setEnabled(context, on)
                    // On Android 13+ the system setting has to allow notifications too.
                    if (on && Build.VERSION.SDK_INT >= 33 && !EpisodeAlerts.canNotify(context)) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(2.dp))
            .background(Kanbu.Card)
            .padding(14.dp)
    ) { content() }
}

/** Connect AniList and copy the MyAnimeList list there; MAL stays the master. */
@Composable
private fun AniListPanel() {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val connected by app.aniListAuth.loggedIn.collectAsState()
    val state by app.aniListSync.state.collectAsState()
    var removeMissing by remember { mutableStateOf(app.aniListSync.removeMissing) }
    var showUnmatched by remember { mutableStateOf(false) }
    Panel {
        Text("AniList", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(8.dp))
        when {
            !app.aniListAuth.isConfigured -> {
                Text(
                    "AniList sync isn't set up in this build. Register an app at anilist.co/settings/developer " +
                        "with the redirect URL below, put its Client ID in local.properties as anilist.clientId, and rebuild.",
                    color = Kanbu.TextDim, fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(com.ricky.kanbu.data.anilist.AniListAuth.REDIRECT_URI, fontFamily = FontFamily.Monospace, color = Kanbu.Accent, fontSize = 14.sp)
            }
            !connected -> {
                Text(
                    "Copy your MyAnimeList list to AniList and keep it up to date. MyAnimeList stays the main list: " +
                        "changes made only on AniList are put back to match it.",
                    color = Kanbu.TextDim, fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                AccentButton("Connect AniList", onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, app.aniListAuth.loginUri()))
                })
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        app.aniListAuth.avatarUrl, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(Kanbu.CardRaised),
                    )
                    Spacer(Modifier.size(12.dp))
                    Column {
                        Text(app.aniListAuth.userName ?: "Connected", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        val status = when {
                            state.running && state.total > 0 -> "Updating AniList: ${state.done} of ${state.total}"
                            state.running -> "Comparing your lists…"
                            state.error != null -> state.error!!
                            state.lastRun > 0 -> "Last synced ${com.ricky.kanbu.ui.components.timeAgo(state.lastRun / 1000)}" +
                                (if (state.lastChanged > 0) " · ${state.lastChanged} updated" else " · up to date")
                            else -> "Copies your list after each change"
                        }
                        Text(status, color = if (state.error != null && !state.running) Kanbu.Reddish else Kanbu.TextDim, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Remove shows deleted from MyAnimeList", color = Color.White, fontSize = 14.sp)
                        Text("Also deletes AniList shows that aren't on your MAL list", color = Kanbu.TextDim, fontSize = 12.sp)
                    }
                    KanbuToggle(
                        checked = removeMissing,
                        onCheckedChange = { removeMissing = it; app.aniListSync.removeMissing = it },
                    )
                }
                if (state.unmatched.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${state.unmatched.size} show${if (state.unmatched.size == 1) "" else "s"} AniList can't match" + if (showUnmatched) " ▲" else " ▼",
                        color = Kanbu.Accent, fontSize = 13.sp,
                        modifier = Modifier.clickable { showUnmatched = !showUnmatched },
                    )
                    if (showUnmatched) Text(state.unmatched.joinToString("\n"), color = Kanbu.TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentButton(if (state.running) "Syncing…" else "Sync now", onClick = {
                        if (state.running) return@AccentButton
                        scope.launch {
                            val r = app.aniListSync.sync()
                            Toast.makeText(
                                context,
                                r.fold({ if (it == 0) "AniList is up to date" else "Updated $it shows on AniList" }, { it.message ?: "AniList sync failed" }),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    })
                    TextButton(onClick = { app.aniListSync.disconnect() }) { Text("Disconnect", color = Kanbu.Reddish) }
                }
            }
        }
    }
}
