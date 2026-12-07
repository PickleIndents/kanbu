package com.ricky.kanbu.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.debrid.AddResult
import com.ricky.kanbu.data.debrid.DebridFile
import com.ricky.kanbu.data.debrid.DebridItem
import com.ricky.kanbu.data.debrid.DebridService
import com.ricky.kanbu.data.debrid.DebridUser
import com.ricky.kanbu.data.debrid.DeviceCode
import com.ricky.kanbu.data.debrid.formatBytes
import com.ricky.kanbu.ui.components.AccentButton
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.OutlineChip
import com.ricky.kanbu.ui.components.openInAppBrowser
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DebridScreen(onBack: () -> Unit, onSettings: () -> Unit, onPlay: (url: String, title: String) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val connected by app.debrid.connected.collectAsState()
    var serviceName by rememberSaveable { mutableStateOf<String?>(null) }
    val service = connected.firstOrNull { it.name == serviceName } ?: connected.firstOrNull()
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var openItem by remember { mutableStateOf<DebridItem?>(null) }
    var unlocked by remember { mutableStateOf<List<DebridFile>?>(null) }
    var deleting by remember { mutableStateOf<DebridItem?>(null) }
    var resolving by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val play: (DebridFile) -> Unit = { file ->
        val client = service?.let { app.debrid.client(it) }
        if (client != null) {
            resolving = true
            scope.launch {
                runCatching { client.streamUrl(file) }
                    .onSuccess { url -> openItem = null; unlocked = null; onPlay(url, file.name) }
                    .onFailure { toast(it.message ?: "Couldn't get a link") }
                resolving = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Debrid", onBack = onBack) {
            if (service != null) {
                IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, "Refresh", tint = Color.White) }
                IconButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, "Add link", tint = Color.White) }
            }
        }
        if (service == null) {
            EmptyState(
                "No debrid service connected",
                "Connect Real-Debrid, AllDebrid, Premiumize or TorBox in Settings to see your files here.",
                action = "Open Settings", onAction = onSettings,
            )
            return@Column
        }
        if (connected.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                connected.forEach { s -> OutlineChip(s.label, { serviceName = s.name }, selected = s == service, logo = com.ricky.kanbu.data.siteLogo(s.domain)) }
            }
        }
        val state = rememberLoad(service, reload) { app.debrid.client(service).items() }
        com.ricky.kanbu.ui.components.LoadingOverlay(resolving, Modifier.fillMaxSize(), label = "Getting the link…") {
            LoadContent(state, Modifier.fillMaxSize(), fullScreen = true) { items ->
                if (items.isEmpty()) {
                    EmptyState("Nothing in ${service.label} yet", "Tap + to add a magnet or a hoster link.", action = "Add link", onAction = { adding = true })
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(items, key = { (it.extra ?: "") + it.id }) { item ->
                            ItemCard(item, onOpen = { if (item.ready) openItem = item else toast("Still ${item.status.lowercase().ifBlank { "processing" }}") }, onDelete = { deleting = item })
                        }
                    }
                }
            }
        }
    }

    if (adding && service != null) {
        AddLinkDialog(service, onDismiss = { adding = false }) { result ->
            adding = false
            when (result) {
                is AddResult.Added -> { toast("Added: ${result.name}"); reload++ }
                is AddResult.Unlocked -> unlocked = result.files
            }
        }
    }
    openItem?.let { item ->
        val files = rememberLoad(service, item.id) { app.debrid.client(service!!).files(item) }
        FilesDialog(item.name, onDismiss = { openItem = null }) {
            LoadContent(files) { list -> FileList(list, play) }
        }
    }
    unlocked?.let { list -> FilesDialog("Unlocked link", onDismiss = { unlocked = null }) { FileList(list, play) } }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = Kanbu.Card,
            title = { Text("Delete from ${service?.label}?", color = Color.White) },
            text = { Text(item.name, color = Kanbu.Text) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch {
                        runCatching { app.debrid.client(service!!).delete(item) }
                            .onSuccess { reload++ }.onFailure { toast(it.message ?: "Couldn't delete") }
                    }
                }) { Text("Delete", color = Kanbu.Reddish) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel", color = Kanbu.TextDim) } },
        )
    }
}

@Composable
private fun ItemCard(item: DebridItem, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onOpen).padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                listOf(formatBytes(item.size), if (item.ready) "Ready" else "${item.status} ${(item.progress * 100).toInt()}%").filter { it.isNotBlank() }.joinToString(" · "),
                color = if (item.ready) Kanbu.Green else Kanbu.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            )
            if (!item.ready) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { item.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(end = 4.dp), color = Kanbu.Accent, trackColor = Kanbu.CardRaised)
            }
        }
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete", tint = Kanbu.TextDim) }
    }
}

@Composable
private fun FilesDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kanbu.Card,
        title = { Text(title, color = Color.White, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = { Box(Modifier.heightIn(max = 460.dp)) { content() } },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = Kanbu.TextDim) } },
    )
}

@Composable
private fun FileList(files: List<DebridFile>, onPlay: (DebridFile) -> Unit) {
    if (files.isEmpty()) {
        Text("No files yet.", color = Kanbu.TextDim)
        return
    }
    val sorted = files.sortedWith(compareByDescending<DebridFile> { it.isVideo }.thenBy { it.name.lowercase() })
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(sorted, key = { it.ref + it.name }) { f ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.CardRaised).clickable { onPlay(f) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (f.isVideo) Icons.Filled.PlayArrow else Icons.Filled.InsertDriveFile, null, tint = if (f.isVideo) Kanbu.Accent else Kanbu.TextDim, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, color = if (f.isVideo) Color.White else Kanbu.TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (f.size > 0) Text(formatBytes(f.size), color = Kanbu.TextDim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun AddLinkDialog(service: DebridService, onDismiss: () -> Unit, onResult: (AddResult) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kanbu.Card,
        title = { Text("Add to ${service.label}", color = Color.White) },
        text = {
            Column {
                OutlinedTextField(
                    value = link, onValueChange = { link = it; error = null },
                    label = { Text("Magnet or hoster link") }, minLines = 2, maxLines = 4, isError = error != null,
                    supportingText = { Text(error ?: "Magnets are added to your account; hoster links are unlocked to play now.") },
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Kanbu.Accent, trackColor = Kanbu.CardRaised)
            }
        },
        confirmButton = {
            TextButton(enabled = link.isNotBlank() && !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { app.debrid.client(service).add(link) }
                        .onSuccess(onResult).onFailure { error = it.message ?: "Couldn't add it" }
                    busy = false
                }
            }) { Text("Add", color = Kanbu.Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}

private fun untilText(user: DebridUser): String {
    val until = user.premiumUntil ?: return if (user.premium) "Premium" else "Free account"
    val date = DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(until))
    return if (user.premium) "Premium until $date" else "Premium ended $date"
}

@Composable
fun DebridPanel() {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val connected by app.debrid.connected.collectAsState()
    var connecting by remember { mutableStateOf<DebridService?>(null) }
    var editingSearch by remember { mutableStateOf(false) }
    var editingSubs by remember { mutableStateOf(false) }
    var subsConfigured by remember { mutableStateOf(app.openSubtitles.isConfigured) }
    var searchConfigured by remember { mutableStateOf(app.episodes.isConfigured) }
    Column(
        Modifier.padding(horizontal = 10.dp, vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(Kanbu.Card).padding(14.dp),
    ) {
        Text("Debrid services", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("Stream files from your debrid account in Kanbu's player (Drawer → Debrid).", color = Kanbu.TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        DebridService.entries.forEach { s ->
            val signedIn = s in connected
            val user = if (signedIn) rememberLoad(s, "user") { app.debrid.client(s).user() } else null
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                com.ricky.kanbu.ui.components.SiteLogo(com.ricky.kanbu.data.siteLogo(s.domain))
                Column(Modifier.weight(1f)) {
                    Text(s.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    val sub = when (val l = user?.load) {
                        null -> "Not connected"
                        is com.ricky.kanbu.ui.components.Load.Ok -> "${l.value.name} · ${untilText(l.value)}"
                        is com.ricky.kanbu.ui.components.Load.Err -> l.message
                        else -> "Checking…"
                    }
                    Text(sub, color = Kanbu.TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (signedIn) TextButton(onClick = { app.debrid.signOut(s) }) { Text("Disconnect", color = Kanbu.Reddish) }
                else TextButton(onClick = { connecting = s }) { Text("Connect", color = Kanbu.Accent) }
            }
        }
        // The anime-search Worker finds episodes for "Play with debrid" on anime pages.
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Episode search", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (searchConfigured) "Ready · finds episodes to play from anime pages" else "Sign in to MyAnimeList to play episodes from anime pages",
                    color = Kanbu.TextDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { editingSearch = true }) { Text(if (searchConfigured) "Change" else "Set up", color = Kanbu.Accent) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("OpenSubtitles", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (subsConfigured) "Ready · search subtitles from the player" else "Add your API key to search subtitles in the player",
                    color = Kanbu.TextDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { editingSubs = true }) { Text(if (subsConfigured) "Change" else "Set up", color = Kanbu.Accent) }
        }
    }
    connecting?.let { s ->
        if (s.usesCode) CodeSignInDialog(s) { connecting = null } else KeySignInDialog(s) { connecting = null }
    }
    if (editingSearch) EpisodeSearchDialog { editingSearch = false; searchConfigured = app.episodes.isConfigured }
    if (editingSubs) OpenSubtitlesDialog { editingSubs = false; subsConfigured = app.openSubtitles.isConfigured }
}

@Composable
private fun EpisodeSearchDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    var url by remember { mutableStateOf(app.episodes.baseUrl) }
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Kanbu.Card,
        title = { Text("Episode search", color = Color.White) },
        text = {
            Column {
                Text(
                    "Kanbu finds episodes through this server, using your MyAnimeList sign-in. " +
                        "A token is only needed for a server of your own that doesn't use MAL sign-in." +
                        if (app.episodes.token.isNotBlank()) " Leave the token empty to keep the current one." else "",
                    color = Kanbu.Text,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Server address") }, singleLine = true)
                OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Token (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = url.startsWith("https://") || url.startsWith("http://"), onClick = {
                app.episodes.baseUrl = url
                if (token.isNotBlank()) app.episodes.token = token
                Toast.makeText(context, "Episode search saved", Toast.LENGTH_SHORT).show()
                onDone()
            }) { Text("Save", color = Kanbu.Accent) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}

/** Real-Debrid / AllDebrid: show a code, open the site to approve it, and wait. */
@Composable
private fun CodeSignInDialog(service: DebridService, onDone: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    var code by remember { mutableStateOf<DeviceCode?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(service) {
        runCatching { app.debrid.startCode(service) }.onSuccess { code = it }.onFailure { error = it.message }
    }
    LaunchedEffect(code) {
        val c = code ?: return@LaunchedEffect
        val until = System.currentTimeMillis() + c.expiresInSeconds * 1000L
        while (System.currentTimeMillis() < until) {
            delay(c.intervalSeconds.coerceAtLeast(3) * 1000L)
            val ok = runCatching { app.debrid.pollCode(service, c) }.getOrElse { error = it.message; return@LaunchedEffect }
            if (ok) {
                Toast.makeText(context, "${service.label} connected", Toast.LENGTH_SHORT).show()
                onDone()
                return@LaunchedEffect
            }
        }
        error = "The code expired. Close this and try again."
    }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Kanbu.Card,
        title = { Text("Connect ${service.label}", color = Color.White) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                val c = code
                when {
                    error != null -> Text(error!!, color = Kanbu.Reddish)
                    c == null -> com.ricky.kanbu.ui.components.KanbuLoader()
                    else -> {
                        Text("Open the page below, sign in, and enter this code:", color = Kanbu.Text, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Text(c.userCode, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                        Spacer(Modifier.height(12.dp))
                        AccentButton("Open ${c.verifyUrl.removePrefix("https://")}", onClick = { openInAppBrowser(context, c.verifyUrl) }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = Kanbu.Accent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Waiting for you to approve…", color = Kanbu.TextDim, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}

/** Premiumize / TorBox: paste the API key from the account page. */
@Composable
private fun KeySignInDialog(service: DebridService, onDone: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Kanbu.Card,
        title = { Text("Connect ${service.label}", color = Color.White) },
        text = {
            Column {
                Text("Paste your API key. You'll find it on your ${service.label} account page.", color = Kanbu.Text)
                service.keyPage?.let { page ->
                    Text("Open account page", color = Kanbu.Accent, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 8.dp).clickable { openInAppBrowser(context, page) })
                }
                OutlinedTextField(value = key, onValueChange = { key = it; error = null }, label = { Text("API key") }, singleLine = true,
                    isError = error != null, supportingText = error?.let { { Text(it) } })
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Kanbu.Accent, trackColor = Kanbu.CardRaised)
            }
        },
        confirmButton = {
            TextButton(enabled = key.isNotBlank() && !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { app.debrid.signInWithKey(service, key) }
                        .onSuccess { Toast.makeText(context, "${service.label} connected as ${it.name}", Toast.LENGTH_SHORT).show(); onDone() }
                        .onFailure { error = it.message ?: "That key didn't work" }
                    busy = false
                }
            }) { Text("Connect", color = Kanbu.Accent) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}

/** OpenSubtitles API key, and an optional login for a bigger daily download quota. */
@Composable
private fun OpenSubtitlesDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val subs = app.openSubtitles
    var key by remember { mutableStateOf("") }
    var user by remember { mutableStateOf(subs.username) }
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Kanbu.Card,
        title = { Text("OpenSubtitles", color = Color.White) },
        text = {
            Column {
                Text(
                    "Create a free API consumer on opensubtitles.com and paste its key. A login is optional and gives more downloads a day." +
                        if (subs.isConfigured) " Leave fields empty to keep what's saved." else "",
                    color = Kanbu.Text,
                )
                Text("Open opensubtitles.com", color = Kanbu.Accent, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 8.dp).clickable { openInAppBrowser(context, "https://www.opensubtitles.com/en/consumers") })
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("API key") }, singleLine = true)
                OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username (optional)") }, singleLine = true)
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it }, label = { Text("Password (optional)") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (key.isNotBlank()) subs.apiKey = key
                if (user != subs.username) subs.username = user
                if (pass.isNotBlank()) subs.password = pass
                Toast.makeText(context, "OpenSubtitles saved", Toast.LENGTH_SHORT).show()
                onDone()
            }) { Text("Save", color = Kanbu.Accent) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}
