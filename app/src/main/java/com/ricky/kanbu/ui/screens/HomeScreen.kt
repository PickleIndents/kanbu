package com.ricky.kanbu.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.ui.components.AnimeCard
import com.ricky.kanbu.ui.components.CardBadge
import com.ricky.kanbu.ui.components.CardGrid
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTabs
import com.ricky.kanbu.ui.components.ScreenTitle
import com.ricky.kanbu.ui.components.progressText
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val loggedIn by app.auth.loggedIn.collectAsState()
    var syncing by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(0) }

    val all by app.library.observeAll().collectAsState(initial = emptyList())
    val status = ListStatus.entries[tab]
    val entries = all.filter { it.status == status.key }.sortedByDescending { it.updatedAt }
    val titles = ListStatus.entries.map { s -> "${s.label} ${all.count { it.status == s.key }}" }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Home") {
            if (loggedIn) {
                IconButton(
                    onClick = {
                        if (syncing) return@IconButton
                        syncing = true
                        scope.launch {
                            val result = app.library.sync()
                            val notesResult = app.sync.syncNow()
                            syncing = false
                            val msg = result.fold(
                                { count -> notesResult.exceptionOrNull()?.let { "Synced $count shows. Notes: ${it.message}" } ?: "Synced $count shows, notes and favourites" },
                                { it.message ?: "Sync failed" },
                            )
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    if (syncing) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    else Icon(Icons.Filled.Sync, contentDescription = "Sync with MyAnimeList", tint = Color.White)
                }
            }
        }
        KanbuTabs(titles, tab, { tab = it })

        if (entries.isEmpty()) {
            EmptyState(
                title = "No ${status.label.lowercase()} shows",
                body = if (all.isEmpty() && !loggedIn) "Find a show in Explore or Search and add it, or sign in to MyAnimeList on the Profile tab to bring in your list."
                else "Shows you mark as ${status.label.lowercase()} appear here.",
            )
        } else {
            CardGrid(entries, key = { it.animeId }) { entry ->
                AnimeCard(
                    title = entry.title,
                    imageUrl = entry.imageUrl,
                    onClick = { onOpenAnime(entry.animeId) },
                    score = entry.score.takeIf { it > 0 }?.toString(),
                    badge = if (entry.airing) CardBadge("Airing", Kanbu.Accent) else null,
                    subtitle = progressText(entry.watched, entry.totalEpisodes),
                )
            }
        }
    }
}
