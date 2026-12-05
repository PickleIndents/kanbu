package com.ricky.kanbu.ui.screens

import com.ricky.kanbu.ui.components.shown
import com.ricky.kanbu.data.titles
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.ui.components.CardBadge
import com.ricky.kanbu.ui.components.CardGrid
import com.ricky.kanbu.ui.components.CoverCard
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTabs
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

/** AnYme's tab order. */
private val HOME_TABS = listOf(ListStatus.WATCHING, ListStatus.PLANNED, ListStatus.ON_HOLD, ListStatus.COMPLETED, ListStatus.DROPPED)

private enum class Sort(val label: String) { UPDATED("Last updated"), TITLE("Title"), SCORE("Your score"), PROGRESS("Progress") }

@Composable
fun HomeScreen(onOpenAnime: (Int) -> Unit, onSettings: () -> Unit, onSearch: () -> Unit, onSearchList: () -> Unit = {}) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val loggedIn by app.auth.loggedIn.collectAsState()
    var syncing by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var sort by rememberSaveable { mutableStateOf(Sort.UPDATED) }
    var sortDialog by remember { mutableStateOf(false) }

    val all by app.library.observeAll().collectAsState(initial = emptyList())
    val status = HOME_TABS[tab]
    val entries = all.filter { it.status == status.key }.let { list ->
        when (sort) {
            Sort.UPDATED -> list.sortedByDescending { it.updatedAt }
            Sort.TITLE -> list.sortedBy { it.title.lowercase() }
            Sort.SCORE -> list.sortedByDescending { it.score }
            Sort.PROGRESS -> list.sortedByDescending { e -> e.totalEpisodes?.takeIf { it > 0 }?.let { e.watched.toFloat() / it } ?: 0f }
        }
    }
    val titles = HOME_TABS.map { s -> "${if (s == ListStatus.PLANNED) "Plan to watch" else s.label} (${all.count { it.status == s.key }})" }

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Home") {
            IconButton(onClick = {
                if (!loggedIn) { onSettings(); return@IconButton }
                if (syncing) return@IconButton
                syncing = true
                scope.launch {
                    val result = app.library.sync()
                    val notes = app.sync.syncNow()
                    syncing = false
                    val msg = result.fold(
                        { count -> notes.exceptionOrNull()?.let { "Synced $count shows. Notes: ${it.message}" } ?: "Synced $count shows, notes and favorites" },
                        { it.message ?: "Sync failed" },
                    )
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }) {
                if (syncing) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                else Icon(Icons.Filled.Refresh, "Sync with MyAnimeList", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, "Search", tint = Color.White, modifier = Modifier.size(28.dp)) }
            IconButton(onClick = { sortDialog = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort", tint = Color.White, modifier = Modifier.size(28.dp)) }
        }
        KanbuTabs(titles, tab, { tab = it })
        // Opens the search over your whole list (every status).
        ListSearchBar(onSearchList)

        when {
            all.isEmpty() && !loggedIn -> EmptyState(
                "",
                "With a MyAnimeList account you can keep track of what you are watching, receive recommendations and more!",
                action = "Login",
                onAction = onSettings,
            )
            entries.isEmpty() -> EmptyState("", "Nothing here yet. Shows you mark as ${status.label.lowercase()} show up here.")
            else -> CardGrid(entries, key = { it.animeId }) { entry ->
                CoverCard(
                    title = entry.titles().shown(),
                    imageUrl = entry.imageUrl,
                    onClick = { onOpenAnime(entry.animeId) },
                    width = null,
                    badge = entry.type?.let { CardBadge(it) },
                    bottomBadge = if (entry.airing) CardBadge("Airing", Kanbu.Accent) else null,
                    score = entry.score.takeIf { it > 0 }?.toString(),
                    footer = "${entry.watched}/${entry.totalEpisodes?.takeIf { it > 0 } ?: "?"}",
                )
            }
        }
    }

    if (sortDialog) {
        AlertDialog(
            onDismissRequest = { sortDialog = false },
            containerColor = Kanbu.Card,
            title = { Text("Sort by", color = Color.White) },
            text = {
                Column {
                    Sort.entries.forEach { s ->
                        Text(
                            s.label,
                            color = if (s == sort) Kanbu.Accent else Color.White,
                            fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth().clickable { sort = s; sortDialog = false }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { sortDialog = false }) { Text("Cancel", color = Kanbu.TextDim) } },
        )
    }
}

/** "Search your list" bar under the Home tabs; tapping it opens the search over your whole list. */
@Composable
private fun ListSearchBar(onClick: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth().height(44.dp)
            .clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = Kanbu.TextDim, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text("Search your list", color = Kanbu.TextDim, fontSize = 16.sp)
    }
}
