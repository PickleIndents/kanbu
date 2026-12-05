@file:OptIn(ExperimentalLayoutApi::class)

package com.ricky.kanbu.ui.screens

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.ui.components.AnimeCard
import com.ricky.kanbu.ui.components.CardBadge
import com.ricky.kanbu.ui.components.CardGrid
import com.ricky.kanbu.ui.components.KanbuTabs
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.ScreenTitle
import com.ricky.kanbu.ui.components.formatScore
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch
import java.time.LocalDate

private val exploreTabs = listOf("This season", "Schedule", "Top airing", "Most popular", "Top rated", "Upcoming")
private val days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

@Composable
fun ExploreScreen(onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(0) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now().dayOfWeek.value - 1) }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val byId = library.associateBy { it.animeId }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Explore") {
            IconButton(onClick = {
                scope.launch {
                    runCatching { app.catalog.random() }
                        .onSuccess { onOpenAnime(it.malId) }
                        .onFailure { Toast.makeText(context, "Couldn't pick a random show. Try again.", Toast.LENGTH_SHORT).show() }
                }
            }) { Icon(Icons.Filled.Shuffle, contentDescription = "Random anime", tint = Color.White) }
        }
        KanbuTabs(exploreTabs, tab, { tab = it })

        if (tab == 1) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                days.forEachIndexed { i, d ->
                    FilterChip(
                        selected = i == day,
                        onClick = { day = i },
                        label = { Text(d.replaceFirstChar { it.uppercase() }.take(3)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Kanbu.Card,
                            labelColor = Kanbu.TextDim,
                            selectedContainerColor = Kanbu.Accent,
                            selectedLabelColor = Color.White,
                        ),
                        border = null,
                    )
                }
            }
        }

        val state = rememberLoad(tab, if (tab == 1) day else -1) {
            when (tab) {
                0 -> app.catalog.seasonNow()
                1 -> app.catalog.schedule(days[day])
                2 -> app.catalog.topAiring()
                3 -> app.catalog.popular()
                4 -> app.catalog.topAllTime()
                else -> app.catalog.upcoming()
            }.distinctBy { it.malId }
        }
        Box(Modifier.fillMaxSize()) {
            LoadContent(state) { list ->
                AnimeGrid(list, byId, onOpenAnime)
            }
        }
    }
}

@Composable
fun AnimeGrid(list: List<Anime>, library: Map<Int, LibraryEntry>, onOpenAnime: (Int) -> Unit) {
    CardGrid(list, key = { it.malId }) { anime ->
        val entry = library[anime.malId]
        AnimeCard(
            title = anime.title,
            imageUrl = anime.imageUrl,
            onClick = { onOpenAnime(anime.malId) },
            score = formatScore(anime.score),
            badge = when {
                entry != null -> ListStatus.of(entry.status).let { CardBadge(it.label, Kanbu.statusColor(it)) }
                anime.airing -> CardBadge("Airing", Kanbu.Accent)
                else -> null
            },
            subtitle = listOfNotNull(anime.type, anime.episodes?.let { "$it eps" }).joinToString(" · "),
        )
    }
}
