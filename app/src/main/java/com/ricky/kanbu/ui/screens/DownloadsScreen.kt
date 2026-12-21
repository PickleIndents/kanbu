package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.download.Downloads
import com.ricky.kanbu.data.local.DownloadTask
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.rememberHaptics
import com.ricky.kanbu.ui.theme.Kanbu
import java.io.File

/** Orders for the download lists; [forShow] ones make sense inside a single show's list too. */
enum class DownloadSort(val label: String, val forShow: Boolean = true) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    SHOW("Show name A–Z", forShow = false),
    EPISODE_ASC("Episode: first to last"),
    EPISODE_DESC("Episode: last to first"),
    LARGEST("Largest first"),
    ACTIVE("Downloading first");

    fun sort(tasks: List<DownloadTask>): List<DownloadTask> = when (this) {
        NEWEST -> tasks.sortedByDescending { it.createdAt }
        OLDEST -> tasks.sortedBy { it.createdAt }
        SHOW -> tasks.sortedWith(compareBy<DownloadTask> { it.animeTitle.lowercase() }.thenBy { it.episode })
        EPISODE_ASC -> tasks.sortedWith(compareBy<DownloadTask> { it.episode }.thenBy { it.animeTitle.lowercase() })
        EPISODE_DESC -> tasks.sortedWith(compareByDescending<DownloadTask> { it.episode }.thenBy { it.animeTitle.lowercase() })
        LARGEST -> tasks.sortedByDescending { it.totalBytes }
        // Running, then waiting, paused, failed, and finished last; newest first within each.
        ACTIVE -> tasks.sortedWith(compareBy<DownloadTask> { statusRank(it.status) }.thenByDescending { it.createdAt })
    }

    companion object {
        private fun statusRank(status: String) = when (status) {
            DownloadTask.STATUS_RUNNING -> 0
            DownloadTask.STATUS_QUEUED -> 1
            DownloadTask.STATUS_PAUSED -> 2
            DownloadTask.STATUS_FAILED -> 3
            else -> 4
        }

        /** The saved order (by name), or [default] when there's none yet. */
        fun load(context: android.content.Context, key: String, default: DownloadSort): DownloadSort =
            context.getSharedPreferences("kanbu_settings", android.content.Context.MODE_PRIVATE).getString(key, null)
                ?.let { name -> entries.firstOrNull { it.name == name } } ?: default

        fun save(context: android.content.Context, key: String, sort: DownloadSort) =
            context.getSharedPreferences("kanbu_settings", android.content.Context.MODE_PRIVATE).edit().putString(key, sort.name).apply()
    }
}

/** A sort button that drops down the [options], with a tick on the current one. */
@Composable
private fun SortMenu(current: DownloadSort, options: List<DownloadSort>, onPick: (DownloadSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    androidx.compose.foundation.layout.Box {
        androidx.compose.material3.IconButton(onClick = { open = true }) {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.AutoMirrored.Filled.Sort, "Sort: ${current.label}",
                tint = Color.White, modifier = Modifier.size(28.dp),
            )
        }
        androidx.compose.material3.DropdownMenu(open, { open = false }, containerColor = Kanbu.CardRaised) {
            options.forEach { s ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(s.label, color = if (s == current) Kanbu.Accent else Color.White, fontWeight = if (s == current) FontWeight.Bold else FontWeight.Medium) },
                    trailingIcon = if (s == current) ({ androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Check, null, tint = Kanbu.Accent) }) else null,
                    onClick = { haptics.tick(); open = false; onPick(s) },
                )
            }
        }
    }
}

/** Every download, in the chosen order: progress, speed and time left while running; Play once finished. */
@Composable
fun DownloadsScreen(onBack: () -> Unit, onPlay: (path: String, title: String, animeId: Int, episode: Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val all by app.downloads.all.collectAsState(initial = emptyList())
    val live by app.downloads.live.collectAsState()
    var confirmDelete by remember { mutableStateOf<DownloadTask?>(null) }
    var sort by remember { mutableStateOf(DownloadSort.load(context, SORT_KEY, DownloadSort.NEWEST)) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val tasks = sort.sort(all.filter { matches(it, query) })

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Download Manager", onBack = onBack) {
            if (all.isNotEmpty()) androidx.compose.material3.IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                androidx.compose.material3.Icon(
                    if (searching) androidx.compose.material.icons.Icons.Filled.Close else androidx.compose.material.icons.Icons.Filled.Search,
                    if (searching) "Close search" else "Search downloads", tint = Color.White, modifier = Modifier.size(28.dp),
                )
            }
            if (all.size > 1) SortMenu(sort, DownloadSort.entries) { sort = it; DownloadSort.save(context, SORT_KEY, it) }
        }
        if (searching) {
            val focus = remember { androidx.compose.ui.focus.FocusRequester() }
            androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
            androidx.compose.material3.OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Show, episode or file name", color = Kanbu.TextDim) },
                singleLine = true,
                leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Search, null, tint = Kanbu.TextDim) },
                trailingIcon = if (query.isNotEmpty()) ({
                    androidx.compose.material3.IconButton(onClick = { query = "" }) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Close, "Clear", tint = Kanbu.TextDim)
                    }
                }) else null,
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Kanbu.Accent, unfocusedBorderColor = Kanbu.CardRaised, cursorColor = Kanbu.Accent,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).focusRequester(focus),
            )
        }
        if (all.isEmpty()) {
            EmptyState(
                "No downloads yet",
                "Open a show, tap Watch with a debrid service, and tap the download icon on a source. Finished episodes play here without internet.",
            )
            return@Column
        }
        if (tasks.isEmpty()) {
            EmptyState("Nothing matches", "No downloads match \"${query.trim()}\". Try a show name, \"ep 5\" or part of the file name.")
            return@Column
        }
        // Space used counts every download, whatever the search shows.
        val used = all.sumOf { t -> live[t.id]?.downloaded ?: if (t.status == DownloadTask.STATUS_DONE) t.totalBytes else t.downloadedBytes }
        LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(
                    "${Downloads.formatBytes(used)} on this phone · up to ${Downloads.MAX_PARALLEL} at a time",
                    color = Kanbu.TextDim, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
                )
            }
            items(tasks, key = { it.id }) { task ->
                DownloadRow(
                    task, live[task.id],
                    onPlay = { onPlay(task.filePath, "${task.animeTitle} · Episode ${task.episode}", task.animeId, task.episode) },
                    onPause = { app.downloads.pause(task.id) },
                    onResume = { app.downloads.resume(task.id) },
                    onDelete = { confirmDelete = task },
                )
            }
        }
    }

    confirmDelete?.let { task ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Kanbu.Card,
            title = { Text("Delete download?", color = Color.White) },
            text = { Text("${task.animeTitle} · Episode ${task.episode} will be removed from this phone.", color = Kanbu.Text) },
            confirmButton = { TextButton(onClick = { app.downloads.delete(task.id); confirmDelete = null }) { Text("Delete", color = Kanbu.Reddish) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel", color = Kanbu.TextDim) } },
        )
    }
}

@Composable
private fun DownloadRow(task: DownloadTask, live: Downloads.Live?, onPlay: () -> Unit, onPause: () -> Unit, onResume: () -> Unit, onDelete: () -> Unit) {
    val done = task.status == DownloadTask.STATUS_DONE
    val downloaded = live?.downloaded ?: task.downloadedBytes
    val total = (live?.total ?: task.totalBytes).takeIf { it > 0 }
    val missing = done && !File(task.filePath).exists()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).padding(12.dp)) {
        val sizes = if (total != null) "${Downloads.formatBytes(downloaded)} of ${Downloads.formatBytes(total)}" else Downloads.formatBytes(downloaded)
        val status = when {
            missing -> "The file was removed from the phone"
            done -> Downloads.formatBytes(total ?: downloaded)
            task.status == DownloadTask.STATUS_RUNNING && live != null -> listOfNotNull(
                sizes, "${Downloads.formatBytes(live.bytesPerSecond)}/s",
                total?.let { Downloads.formatEta(it - downloaded, live.bytesPerSecond) },
            ).joinToString(" · ")
            task.status == DownloadTask.STATUS_RUNNING -> "Starting… · $sizes"
            task.status == DownloadTask.STATUS_QUEUED -> "Waiting · $sizes"
            task.status == DownloadTask.STATUS_PAUSED -> "Paused · $sizes"
            else -> "Failed: ${task.error ?: "unknown error"}"
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            DownloadThumbnail(task, playable = done && !missing, onPlay)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(task.animeTitle, color = Color.White, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Episode ${task.episode}", color = Kanbu.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(task.fileName, color = Kanbu.TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (done && !missing) Text(status, color = Kanbu.Text, fontSize = 13.sp)
            }
        }
        if (!done) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (total != null) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth(), color = if (task.status == DownloadTask.STATUS_FAILED) Kanbu.Reddish else Kanbu.Accent,
                trackColor = Kanbu.CardRaised,
            )
        }
        if (!done || missing) {
            Spacer(Modifier.height(6.dp))
            Text(status, color = if (task.status == DownloadTask.STATUS_FAILED || missing) Kanbu.Reddish else Kanbu.Text, fontSize = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            when {
                done && !missing -> RowButton("PLAY", Kanbu.Accent, onPlay)
                task.status == DownloadTask.STATUS_RUNNING || task.status == DownloadTask.STATUS_QUEUED -> RowButton("PAUSE", Kanbu.Text, onPause)
                task.status == DownloadTask.STATUS_FAILED -> RowButton("RETRY", Kanbu.Accent, onResume)
                task.status == DownloadTask.STATUS_PAUSED -> RowButton("RESUME", Kanbu.Accent, onResume)
            }
            Spacer(Modifier.width(4.dp))
            RowButton("DELETE", Kanbu.Reddish, onDelete)
        }
    }
}

/** A frame from the finished episode with a play button on it; the show's cover until then, or if there's no frame to be had. */
@Composable
private fun DownloadThumbnail(task: DownloadTask, playable: Boolean, onPlay: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val haptics = rememberHaptics()
    val picture by androidx.compose.runtime.produceState<Any?>(null, task.id, playable) {
        value = (if (playable) app.downloads.thumbnails.of(task) else null)
            ?: app.library.observe(task.animeId).first()?.imageUrl
            ?: runCatching { app.catalog.anime(task.animeId).imageUrl }.getOrNull()
    }
    Box(
        Modifier.width(124.dp).height(70.dp).clip(RoundedCornerShape(4.dp)).background(Kanbu.CardRaised)
            .then(if (playable) Modifier.clickable { haptics.tick(); onPlay() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(picture, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (playable) Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, "Play episode ${task.episode}", tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun RowButton(text: String, color: Color, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    TextButton(onClick = { haptics.tick(); onClick() }) { Text(text, color = color, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontSize = 14.sp) }
}

/**
 * The anime page's Downloads button: this show's downloaded episodes (play, pause, resume, delete) and a button that
 * opens the debrid source list for the next episode, where the download icon is.
 */
@Composable
fun ShowDownloadsDialog(
    animeId: Int,
    showTitle: String,
    nextEpisode: Int,
    hasDebrid: Boolean,
    onDownloadEpisode: (Int) -> Unit,
    onConnectDebrid: () -> Unit,
    onPlay: (path: String, title: String, episode: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val all by app.downloads.all.collectAsState(initial = emptyList())
    val live by app.downloads.live.collectAsState()
    // Its own remembered order (episode order to start with), separate from the Download Manager's.
    var sort by remember { mutableStateOf(DownloadSort.load(context, SHOW_SORT_KEY, DownloadSort.EPISODE_ASC)) }
    val tasks = sort.sort(all.filter { it.animeId == animeId })
    var confirmDelete by remember { mutableStateOf<DownloadTask?>(null) }
    // The next episode not already downloaded or downloading, from the one after your progress.
    val have = tasks.map { it.episode }.toSet()
    val suggested = generateSequence(nextEpisode.coerceAtLeast(1)) { it + 1 }.first { it !in have }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 32.dp).fillMaxWidth()
                .clip(RoundedCornerShape(4.dp)).background(Kanbu.Background).padding(bottom = 6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().background(Kanbu.Card).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Downloads", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                )
                if (tasks.size > 1) SortMenu(sort, DownloadSort.entries.filter { it.forShow }) { sort = it; DownloadSort.save(context, SHOW_SORT_KEY, it) }
            }
            if (tasks.isEmpty()) {
                Text(
                    "No episodes of $showTitle downloaded yet.",
                    color = Kanbu.Text, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                )
            } else {
                LazyColumn(
                    Modifier.heightIn(max = 460.dp),
                    contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tasks, key = { it.id }) { task ->
                        DownloadRow(
                            task, live[task.id],
                            onPlay = { onPlay(task.filePath, "${task.animeTitle} · Episode ${task.episode}", task.episode) },
                            onPause = { app.downloads.pause(task.id) },
                            onResume = { app.downloads.resume(task.id) },
                            onDelete = { confirmDelete = task },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasDebrid) RowButton("DOWNLOAD EPISODE $suggested", Kanbu.Accent) { onDownloadEpisode(suggested) }
                else RowButton("CONNECT A DEBRID SERVICE", Kanbu.Accent, onConnectDebrid)
                Spacer(Modifier.weight(1f))
                RowButton("CLOSE", Kanbu.TextDim, onDismiss)
            }
        }
    }

    confirmDelete?.let { task ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Kanbu.Card,
            title = { Text("Delete download?", color = Color.White) },
            text = { Text("Episode ${task.episode} will be removed from this phone.", color = Kanbu.Text) },
            confirmButton = { TextButton(onClick = { app.downloads.delete(task.id); confirmDelete = null }) { Text("Delete", color = Kanbu.Reddish) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel", color = Kanbu.TextDim) } },
        )
    }
}

private const val SORT_KEY = "download_sort"
private const val SHOW_SORT_KEY = "show_download_sort"

/**
 * Search in the Download Manager: every word must appear in the show's title or the file name, and a number (or
 * "ep 5", "e05", "episode 5") also matches that episode. Empty matches everything.
 */
private fun matches(task: DownloadTask, query: String): Boolean {
    val words = query.lowercase().replace(Regex("\\b(?:episode|ep|e)\\s*(\\d+)"), "$1").split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return true
    val text = (task.animeTitle + " " + task.fileName).lowercase()
    return words.all { w -> w in text || w.toIntOrNull()?.let { it == task.episode } == true }
}
