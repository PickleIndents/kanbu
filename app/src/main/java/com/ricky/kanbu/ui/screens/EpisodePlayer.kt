package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.debrid.DebridException
import com.ricky.kanbu.data.debrid.DebridService
import com.ricky.kanbu.data.debrid.Prepared
import com.ricky.kanbu.data.search.AudioChoice
import com.ricky.kanbu.data.search.EpisodeResults
import com.ricky.kanbu.data.search.EpisodeSource
import com.ricky.kanbu.data.search.QualityChoice
import com.ricky.kanbu.ui.components.AccentButton
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.OutlineChip
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

/** Cached sources play straight away; others are added to the debrid account to download. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayEpisodeDialog(
    malId: Int,
    showTitle: String,
    startEpisode: Int,
    totalEpisodes: Int?,
    onPlay: (url: String, title: String, episode: Int) -> Unit,
    onSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val connected by app.debrid.connected.collectAsState()
    var episode by remember { mutableStateOf(startEpisode.coerceAtLeast(1)) }
    var audio by remember { mutableStateOf(app.episodes.audio) }
    var quality by remember { mutableStateOf(app.episodes.quality) }
    val setQuality: (QualityChoice) -> Unit = { quality = it; app.episodes.quality = it }
    var cachedOnly by remember { mutableStateOf(app.episodes.cachedOnly) }
    val setCachedOnly: (Boolean) -> Unit = { cachedOnly = it; app.episodes.cachedOnly = it }
    var serviceName by remember { mutableStateOf(app.episodes.service) }
    val service = connected.firstOrNull { it.name == serviceName } ?: connected.firstOrNull()
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Pair<EpisodeSource, Prepared.Pending>?>(null) }

    fun play(source: EpisodeSource) {
        val s = service ?: return
        error = null
        busy = "Getting it ready on ${s.label}…"
        scope.launch {
            runCatching {
                val client = app.debrid.client(s)
                when (val p = client.prepare(source.magnet, source.infoHash)) {
                    is Prepared.Pending -> { pending = source to p; null }
                    is Prepared.Ready -> {
                        busy = "Finding episode $episode…"
                        val file = app.episodes.pickFile(p.files, episode)
                            ?: throw DebridException("Couldn't find episode $episode in this torrent. Try another source.")
                        app.episodes.rememberPick(malId, source)
                        client.streamUrl(file)
                    }
                }
            }.onSuccess { url -> if (url != null) { pending = null; onPlay(url, "$showTitle · Episode $episode", episode) } }
                .onFailure { error = it.message ?: "Couldn't play it" }
            busy = null
        }
    }

    /** Same lookup as [play], then queues the file for download instead of playing it. */
    fun download(source: EpisodeSource) {
        val s = service ?: return
        error = null
        busy = "Getting it ready on ${s.label}…"
        scope.launch {
            runCatching {
                val client = app.debrid.client(s)
                when (val p = client.prepare(source.magnet, source.infoHash)) {
                    is Prepared.Pending -> { pending = source to p; false }
                    is Prepared.Ready -> {
                        busy = "Finding episode $episode…"
                        val file = app.episodes.pickFile(p.files, episode)
                            ?: throw DebridException("Couldn't find episode $episode in this torrent. Try another source.")
                        app.episodes.rememberPick(malId, source)
                        app.downloads.enqueue(malId, showTitle, episode, s, source, file, client.streamUrl(file))
                        true
                    }
                }
            }.onSuccess { queued ->
                if (queued) {
                    pending = null
                    android.widget.Toast.makeText(context, "Downloading episode $episode. See Downloads in the side menu.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }.onFailure { error = it.message ?: "Couldn't download it" }
            busy = null
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 32.dp).fillMaxWidth()
                .clip(RoundedCornerShape(4.dp)).background(Kanbu.Background),
        ) {
            Row(Modifier.fillMaxWidth().background(Kanbu.Card).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Episode", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp).weight(1f))
                IconButton(onClick = { if (episode > 1) { episode--; pending = null; error = null } }, enabled = episode > 1) {
                    Icon(Icons.Filled.Remove, "Previous episode", tint = if (episode > 1) Color.White else Kanbu.TextDim)
                }
                Text("$episode", color = Kanbu.Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(52.dp))
                val canNext = totalEpisodes == null || episode < totalEpisodes
                IconButton(onClick = { if (canNext) { episode++; pending = null; error = null } }, enabled = canNext) {
                    Icon(Icons.Filled.Add, "Next episode", tint = if (canNext) Color.White else Kanbu.TextDim)
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioChoice.entries.forEach { a ->
                    OutlineChip(a.label, { audio = a; app.episodes.audio = a; pending = null }, selected = audio == a, small = true)
                }
                // TorBox and Premiumize can say what's cached; the others can't, so no filter for them.
                if (service == DebridService.TORBOX || service == DebridService.PREMIUMIZE) {
                    Spacer(Modifier.width(8.dp))
                    OutlineChip("Cached only", { setCachedOnly(!cachedOnly) }, selected = cachedOnly, small = true)
                }
                if (connected.size > 1) {
                    Spacer(Modifier.width(8.dp))
                    connected.forEach { s ->
                        OutlineChip(s.label, { serviceName = s.name; app.episodes.service = s.name; pending = null }, selected = s == service, small = true, logo = com.ricky.kanbu.data.siteLogo(s.domain))
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 10.dp, end = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QualityChoice.entries.forEach { q ->
                    OutlineChip(q.label, { setQuality(q); pending = null }, selected = quality == q, small = true)
                }
            }

            com.ricky.kanbu.ui.components.LoadingOverlay(busy != null, Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 520.dp), label = busy) {
                when {
                    service == null -> Message("Connect a debrid service in Settings to play episodes.", "Open Settings", onSettings)
                    !app.episodes.isConfigured -> Message("Sign in to MyAnimeList to play episodes.", "Open Settings", onSettings)
                    pending != null -> PendingView(pending!!.second, service, onRetry = { play(pending!!.first) }, onBack = { pending = null })
                    else -> {
                        val results = rememberLoad(malId, episode, audio, service) { app.episodes.search(malId, episode, audio, service) }
                        LoadContent(results) { r -> SourceList(r, episode, audio, quality, { setQuality(QualityChoice.ALL) }, service, cachedOnly, { setCachedOnly(false) }, ::play, ::download) }
                    }
                }
            }
            error?.let { Text(it, color = Kanbu.Reddish, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) }
            Row(Modifier.fillMaxWidth().padding(end = 6.dp, bottom = 4.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close", color = Kanbu.TextDim) }
            }
        }
    }
}

@Composable
private fun Message(text: String, action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        AccentButton(action, onAction)
    }
}

@Composable
private fun SourceList(
    results: EpisodeResults,
    episode: Int,
    audio: AudioChoice,
    quality: QualityChoice,
    onShowAllQualities: () -> Unit,
    service: DebridService,
    cachedOnly: Boolean,
    onShowUncached: () -> Unit,
    onPick: (EpisodeSource) -> Unit,
    onDownload: (EpisodeSource) -> Unit,
) {
    val atQuality = quality.resolution?.let { res -> results.sources.filter { it.resolution == res } } ?: results.sources
    if (atQuality.isEmpty() && results.sources.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No ${quality.label} sources for episode $episode.", color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            AccentButton("Show all qualities (${results.sources.size})", onShowAllQualities)
        }
        return
    }
    val knowsCache = atQuality.any { it.cached != null }
    val sources = if (knowsCache && cachedOnly) atQuality.filter { it.cached == true } else atQuality
    if (sources.isEmpty() && atQuality.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Nothing for episode $episode is cached on ${service.label} yet. " +
                    "An uncached one has to download to ${service.label} before it plays.",
                color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            AccentButton("Show uncached (${atQuality.size})", onShowUncached)
        }
        return
    }
    if (sources.isEmpty()) {
        val hint = if (audio == AudioChoice.ANY) "Try another episode." else "Try Any, or another episode."
        Text(
            "Nothing found for episode $episode${results.searchedTitle?.let { " of \"$it\"" } ?: ""}. $hint",
            color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp),
        )
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Text(
                if (knowsCache && cachedOnly) "Cached on ${service.label}, best first. These play straight away."
                else if (knowsCache) "Best first. Cached ones play straight away on ${service.label}."
                else "Best first. Popular releases are usually cached on ${service.label}.",
                color = Kanbu.TextDim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        items(sources, key = { it.infoHash }) { s -> SourceRow(s, onDownload = { onDownload(s) }) { onPick(s) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceRow(source: EpisodeSource, onDownload: () -> Unit, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick).padding(10.dp)) {
        // Tap the row to play; the download icon saves the episode to the phone instead.
        Row(verticalAlignment = Alignment.Top) {
            Text(source.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                Icon(androidx.compose.material.icons.Icons.Filled.Download, "Download", tint = Kanbu.Accent, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (source.cached) {
                true -> Tag("Cached", Kanbu.Green)
                false -> Tag("Not cached", Kanbu.TextDim)
                null -> {}
            }
            source.resolution?.let { Tag("${it}p", Kanbu.Accent) }
            Tag(source.audio.uppercase(), if (source.audio == "dub" || source.audio == "dual") Kanbu.Accent else Color.White)
            if (source.isPack) Tag("Batch", Color.White)
            if (source.codec != "unknown") Tag(source.codec.uppercase(), Kanbu.TextDim)
            when (source.source) {
                "bluray" -> Tag("BD", Kanbu.TextDim)
                "web" -> Tag("WEB", Kanbu.TextDim)
            }
            if (source.size.isNotBlank()) Tag(source.size, Kanbu.TextDim)
            Tag(if (source.seeders == 1) "1 seed" else "${source.seeders} seeds", Kanbu.TextDim)
        }
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Kanbu.CardRaised).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun PendingView(p: Prepared.Pending, service: DebridService, onRetry: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Not cached yet", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "${service.label} is downloading it (${p.status.lowercase()}, ${(p.progress * 100).toInt()}%). " +
                "Check again in a few minutes, or go back and pick a cached source.",
            color = Kanbu.Text, fontSize = 14.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(progress = { p.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Kanbu.Accent, trackColor = Kanbu.CardRaised)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AccentButton("Check again", onRetry)
            TextButton(onClick = onBack) { Text("Other sources", color = Kanbu.Accent) }
        }
    }
}
