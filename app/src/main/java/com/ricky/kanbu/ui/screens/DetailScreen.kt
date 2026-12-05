@file:OptIn(ExperimentalLayoutApi::class)

package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.local.EpisodeNote
import com.ricky.kanbu.data.local.FavoriteCharacter
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.ui.components.AccentButton
import com.ricky.kanbu.ui.components.Load
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.formatScore
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

@Composable
fun DetailScreen(animeId: Int, onBack: () -> Unit, onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val state = rememberLoad(animeId) { app.catalog.anime(animeId) }

    Box(Modifier.fillMaxSize()) {
        LoadContent(state, Modifier.padding(top = 56.dp)) { anime ->
            DetailContent(anime, onOpenAnime)
        }
        IconButton(
            onClick = onBack,
            modifier = Modifier.padding(8.dp),
            colors = IconButtonDefaults.iconButtonColors(containerColor = Kanbu.Badge, contentColor = Color.White),
        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
    }
}

private enum class DialogKind { STATUS, PROGRESS, SCORE, NOTE }

@Composable
private fun DetailContent(anime: Anime, onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val entry by app.library.observe(anime.malId).collectAsState(initial = null)
    val notes by app.notes.forAnime(anime.malId).collectAsState(initial = emptyList())
    val favoriteIds by app.favorites.ids().collectAsState(initial = emptyList())
    val characters = rememberLoad(anime.malId) { app.catalog.characters(anime.malId) }
    val recommendations = rememberLoad(anime.malId) { app.catalog.recommendations(anime.malId).take(15) }
    var dialog by remember { mutableStateOf<DialogKind?>(null) }
    var editingNote by remember { mutableStateOf<EpisodeNote?>(null) }
    var synopsisOpen by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        // Cover banner
        item {
            Box(Modifier.fillMaxWidth().height(280.dp).background(Kanbu.CardRaised)) {
                AsyncImage(anime.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0.45f to Color.Transparent, 1f to Kanbu.Background)
                    )
                )
            }
        }
        // Title and facts
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(anime.title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                anime.titleEnglish?.takeIf { it != anime.title }?.let {
                    Text(it, color = Kanbu.TextDim, fontSize = 14.sp)
                }
                Spacer(Modifier.height(6.dp))
                val facts = listOfNotNull(
                    anime.type,
                    anime.episodes?.let { "$it eps" },
                    anime.status,
                    anime.season?.let { s -> "${s.replaceFirstChar { it.uppercase() }} ${anime.year ?: ""}".trim() },
                    anime.broadcast?.string?.takeIf { anime.airing },
                )
                Text(facts.joinToString(" · "), color = Kanbu.TextDim, fontSize = 13.sp)
                val stats = listOfNotNull(
                    formatScore(anime.score)?.let { "Score $it" },
                    anime.rank?.let { "Rank #$it" },
                    anime.members?.let { "%,d members".format(it) },
                    anime.studios.firstOrNull()?.name,
                )
                if (stats.isNotEmpty()) Text(stats.joinToString(" · "), color = Kanbu.TextDim, fontSize = 13.sp)
                if (anime.genres.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        anime.genres.forEach { g ->
                            Text(
                                g.name,
                                fontSize = 12.sp,
                                color = Kanbu.Text,
                                modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Kanbu.Card)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
        // AnYme's status / progress / score row
        item {
            Spacer(Modifier.height(14.dp))
            val current = entry
            if (current == null) {
                AccentButton(
                    "Add to list",
                    onClick = { dialog = DialogKind.STATUS },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            } else {
                StatusRow(current, onStatus = { dialog = DialogKind.STATUS }, onProgress = { dialog = DialogKind.PROGRESS }, onScore = { dialog = DialogKind.SCORE })
                val total = current.totalEpisodes
                if (total == null || current.watched < total) {
                    TextButton(
                        onClick = { scope.launch { app.library.setProgress(current, current.watched + 1) } },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) { Text("+1 episode (watched ${current.watched + 1})", color = Kanbu.Accent, fontWeight = FontWeight.Bold) }
                }
            }
        }
        // Synopsis
        anime.synopsis?.let { synopsis ->
            item {
                Section("Synopsis")
                Text(
                    synopsis,
                    color = Kanbu.Text,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    maxLines = if (synopsisOpen) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 10.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(2.dp))
                        .background(Kanbu.Card)
                        .clickable { synopsisOpen = !synopsisOpen }
                        .padding(12.dp),
                )
            }
        }
        // Kanon: episode notes
        item {
            Section("Episode notes") {
                IconButton(onClick = { editingNote = null; dialog = DialogKind.NOTE }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add a note", tint = Kanbu.Accent)
                }
            }
            if (notes.isEmpty()) {
                Text(
                    "Jot down thoughts on an episode. Notes stay on this phone.",
                    color = Kanbu.TextDim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        items(notes, key = { "note-${it.episode}" }) { note ->
            Row(
                Modifier
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(2.dp))
                    .background(Kanbu.Card)
                    .clickable { editingNote = note; dialog = DialogKind.NOTE }
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Episode ${note.episode}", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    Text(note.text, color = Kanbu.Text, fontSize = 14.sp)
                }
                IconButton(onClick = { scope.launch { app.notes.delete(note.animeId, note.episode) } }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete note", tint = Kanbu.TextDim)
                }
            }
        }
        // Kanon: favourite characters
        item {
            Section("Characters")
            when (val load = characters.load) {
                is Load.Ok -> if (load.value.isEmpty()) {
                    Text("No characters listed yet.", color = Kanbu.TextDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
                } else {
                    LazyRow(contentPadding = PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(load.value.take(30), key = { it.character.malId }) { role ->
                            val c = role.character
                            val isFavorite = c.malId in favoriteIds
                            CharacterTile(
                                name = c.name,
                                subtitle = role.voiceActors.firstOrNull { it.language == "Japanese" }?.person?.name ?: role.role,
                                imageUrl = c.imageUrl,
                                favorite = isFavorite,
                                onToggle = {
                                    scope.launch {
                                        if (isFavorite) app.favorites.delete(c.malId)
                                        else app.favorites.upsert(
                                            FavoriteCharacter(c.malId, anime.malId, anime.title, c.name, c.imageUrl, System.currentTimeMillis())
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
                else -> LoadContent(characters) {}
            }
        }
        // Recommendations
        item {
            val load = recommendations.load
            if (load is Load.Ok && load.value.isNotEmpty()) {
                Section("If you like this")
                LazyRow(contentPadding = PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(load.value, key = { it.entry.malId }) { rec ->
                        Column(
                            Modifier.width(100.dp).clip(RoundedCornerShape(2.dp)).background(Kanbu.Card)
                                .clickable { onOpenAnime(rec.entry.malId) }
                        ) {
                            AsyncImage(rec.entry.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(140.dp))
                            Text(
                                rec.entry.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Kanbu.Text,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(5.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // ---- Dialogs ----
    when (dialog) {
        DialogKind.STATUS -> StatusDialog(
            current = entry?.let { ListStatus.of(it.status) },
            onPick = { status ->
                scope.launch {
                    val e = entry
                    if (e == null) app.library.add(anime, status) else app.library.setStatus(e, status)
                }
                dialog = null
            },
            onRemove = if (entry != null) ({ scope.launch { app.library.remove(anime.malId) }; dialog = null }) else null,
            onDismiss = { dialog = null },
        )
        DialogKind.PROGRESS -> entry?.let { e ->
            NumberDialog("Episodes watched", e.watched, max = e.totalEpisodes, onSave = { v -> scope.launch { app.library.setProgress(e, v) }; dialog = null }, onDismiss = { dialog = null })
        }
        DialogKind.SCORE -> entry?.let { e ->
            ScoreDialog(e.score, onPick = { v -> scope.launch { app.library.setScore(e, v) }; dialog = null }, onDismiss = { dialog = null })
        }
        DialogKind.NOTE -> NoteDialog(
            note = editingNote,
            defaultEpisode = editingNote?.episode ?: (entry?.watched?.takeIf { it > 0 } ?: 1),
            onSave = { episode, text ->
                scope.launch {
                    editingNote?.let { old -> if (old.episode != episode) app.notes.delete(old.animeId, old.episode) }
                    app.notes.upsert(EpisodeNote(anime.malId, anime.title, episode, text.take(512), System.currentTimeMillis()))
                }
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

@Composable
private fun Section(title: String, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
        action()
    }
}

/** Three columns split by thin dividers, after AnYme's better_anime_status_info layout. */
@Composable
private fun StatusRow(entry: LibraryEntry, onStatus: () -> Unit, onProgress: () -> Unit, onScore: () -> Unit) {
    val status = ListStatus.of(entry.status)
    Row(Modifier.fillMaxWidth().height(56.dp)) {
        StatusCell(status.label, "status", Kanbu.statusColor(status), onStatus, Modifier.weight(1f))
        Box(Modifier.width(1.dp).fillMaxHeight().background(Kanbu.Divider))
        StatusCell("${entry.watched}/${entry.totalEpisodes ?: "?"}", "progress", Color.White, onProgress, Modifier.weight(1f))
        Box(Modifier.width(1.dp).fillMaxHeight().background(Kanbu.Divider))
        StatusCell(if (entry.score > 0) entry.score.toString() else "–", "score", Color.White, onScore, Modifier.weight(1f))
    }
}

@Composable
private fun StatusCell(value: String, label: String, color: Color, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 13.sp, color = Kanbu.TextDim)
    }
}

@Composable
private fun CharacterTile(name: String, subtitle: String, imageUrl: String?, favorite: Boolean, onToggle: () -> Unit) {
    Column(Modifier.width(96.dp).clip(RoundedCornerShape(2.dp)).background(Kanbu.Card)) {
        Box {
            AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(130.dp))
            IconButton(
                onClick = onToggle,
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(32.dp).clip(CircleShape)
                    .background(if (favorite) Kanbu.Heart else Kanbu.Badge),
            ) {
                Icon(
                    if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (favorite) "Remove from favourites" else "Add to favourites",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Text(name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Kanbu.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp, end = 5.dp, top = 4.dp))
        Text(subtitle, fontSize = 10.sp, color = Kanbu.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp, end = 5.dp, bottom = 5.dp))
    }
}

// ---- Dialogs ----

@Composable
private fun StatusDialog(current: ListStatus?, onPick: (ListStatus) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kanbu.Card,
        title = { Text("Status", color = Color.White) },
        text = {
            Column {
                ListStatus.entries.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Kanbu.statusColor(s)))
                        Spacer(Modifier.width(12.dp))
                        Text(s.label, color = if (s == current) Kanbu.Accent else Kanbu.Text, fontWeight = if (s == current) FontWeight.Bold else FontWeight.Normal, fontSize = 16.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove from list", color = Kanbu.Reddish) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}

@Composable
private fun NumberDialog(title: String, initial: Int, max: Int?, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    val value = text.toIntOrNull()
    val valid = value != null && value >= 0 && (max == null || max == 0 || value <= max)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kanbu.Card,
        title = { Text(title, color = Color.White) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(5) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { Text(if (max != null && max > 0) "Out of $max episodes" else "Total episodes not known yet") },
                isError = !valid,
            )
        },
        confirmButton = { TextButton(onClick = { if (valid) onSave(value!!) }) { Text("Save", color = Kanbu.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}

@Composable
private fun ScoreDialog(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val labels = listOf("No score", "Appalling", "Horrible", "Very bad", "Bad", "Average", "Fine", "Good", "Very good", "Great", "Masterpiece")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kanbu.Card,
        title = { Text("Score", color = Color.White) },
        text = {
            LazyColumn(Modifier.height(360.dp)) {
                items((10 downTo 0).toList()) { s ->
                    Text(
                        if (s == 0) labels[0] else "$s  ·  ${labels[s]}",
                        color = if (s == current) Kanbu.Accent else Kanbu.Text,
                        fontWeight = if (s == current) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 16.sp,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}

@Composable
private fun NoteDialog(note: EpisodeNote?, defaultEpisode: Int, onSave: (Int, String) -> Unit, onDismiss: () -> Unit) {
    var episodeText by remember { mutableStateOf(defaultEpisode.toString()) }
    var text by remember { mutableStateOf(note?.text ?: "") }
    val episode = episodeText.toIntOrNull()
    val valid = episode != null && episode > 0 && text.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kanbu.Card,
        title = { Text(if (note == null) "New note" else "Edit note", color = Color.White) },
        text = {
            Column {
                OutlinedTextField(
                    value = episodeText,
                    onValueChange = { episodeText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Episode") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(512) },
                    label = { Text("Note") },
                    supportingText = { Text("${text.length}/512") },
                    minLines = 3,
                )
            }
        },
        confirmButton = { TextButton(onClick = { if (valid) onSave(episode!!, text.trim()) }) { Text("Save", color = Kanbu.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}
