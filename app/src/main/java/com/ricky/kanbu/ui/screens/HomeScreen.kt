package com.ricky.kanbu.ui.screens

import com.ricky.kanbu.ui.components.swipeTabs
import com.ricky.kanbu.ui.components.MenuTarget
import com.ricky.kanbu.ui.components.AnimeMenuKind
import com.ricky.kanbu.ui.components.rememberAnimeMenu
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.produceState
import com.ricky.kanbu.data.anilist.ShowDates
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.ui.components.shown
import com.ricky.kanbu.data.titles
import com.ricky.kanbu.data.TitleLanguage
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

private val HOME_TABS = listOf(ListStatus.WATCHING, ListStatus.PLANNED, ListStatus.ON_HOLD, ListStatus.COMPLETED, ListStatus.DROPPED)

/** "3/7/12" (watched / aired / total) while episodes are still coming out, else "3/12". */
private fun listEpisodes(e: LibraryEntry, aired: Int?): String {
    val total = e.totalEpisodes?.takeIf { it > 0 }?.toString() ?: "?"
    return if (aired != null && aired > e.watched && aired.toString() != total) "${e.watched}/$aired/$total" else "${e.watched}/$total"
}

/** Shows with no value for the field (no score date, not airing…) always go last. */
private enum class HomeSort(val label: String, val desc: Boolean, val needsDates: Boolean = false) {
    NAME_ASC("Names ASC", false), NAME_DESC("Names DESC", true),
    SCORE_ASC("Score ASC", false), SCORE_DESC("Score DESC", true),
    EPISODES_ASC("Episodes ASC", false), EPISODES_DESC("Episodes DESC", true),
    UPDATED_ASC("Last Updated ASC", false), UPDATED_DESC("Last Updated DESC", true),
    PROGRESS_ASC("Progress ASC", false), PROGRESS_DESC("Progress DESC", true),
    NEXT_ASC("Next Release ASC", false, true), NEXT_DESC("Next Release DESC", true, true),
    START_ASC("Start Date ASC", false, true), START_DESC("Start Date DESC", true, true),
}

private fun List<LibraryEntry>.sortedFor(sort: HomeSort, dates: Map<Int, ShowDates>, language: TitleLanguage): List<LibraryEntry> {
    val name = { e: LibraryEntry -> e.titles().pick(language).lowercase() }
    if (sort == HomeSort.NAME_ASC) return sortedBy(name)
    if (sort == HomeSort.NAME_DESC) return sortedByDescending(name)
    val key: (LibraryEntry) -> Double? = when (sort) {
        HomeSort.SCORE_ASC, HomeSort.SCORE_DESC -> { e -> e.score.takeIf { it > 0 }?.toDouble() }
        HomeSort.EPISODES_ASC, HomeSort.EPISODES_DESC -> { e -> e.totalEpisodes?.takeIf { it > 0 }?.toDouble() }
        HomeSort.UPDATED_ASC, HomeSort.UPDATED_DESC -> { e -> e.updatedAt.toDouble() }
        HomeSort.PROGRESS_ASC, HomeSort.PROGRESS_DESC -> { e -> e.totalEpisodes?.takeIf { it > 0 }?.let { e.watched.toDouble() / it } }
        HomeSort.NEXT_ASC, HomeSort.NEXT_DESC -> { e -> dates[e.animeId]?.nextAiringAt?.toDouble() }
        else -> { e -> dates[e.animeId]?.start?.toDouble() }
    }
    val byKey = Comparator<LibraryEntry> { a, b ->
        val x = key(a); val y = key(b)
        when {
            x == null && y == null -> 0
            x == null -> 1
            y == null -> -1
            sort.desc -> y.compareTo(x)
            else -> x.compareTo(y)
        }
    }
    return sortedWith(byKey.thenBy(name))
}

@Composable
fun HomeScreen(onOpenAnime: (Int) -> Unit, onSettings: () -> Unit, onSearch: () -> Unit, onSearchList: () -> Unit = {}) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.LIBRARY, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val loggedIn by app.auth.loggedIn.collectAsState()
    var syncing by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var sort by remember { mutableStateOf(runCatching { HomeSort.valueOf(app.settings.homeSort ?: "") }.getOrDefault(HomeSort.UPDATED_DESC)) }
    var sortDialog by remember { mutableStateOf(false) }
    var signInPrompt by remember { mutableStateOf(false) }

    val all by app.library.observeAll().collectAsState(initial = emptyList())
    // The last tab (after every status) is All.
    val status = HOME_TABS.getOrNull(tab)
    val inTab = if (status == null) all else all.filter { it.status == status.key }
    // Moved-to-top order comes from Kanbu's sync server, so it applies only when signed in.
    val pinned = app.marks.pinned.collectAsState(initial = emptyMap()).value.takeIf { loggedIn }.orEmpty()
    // Release and start dates aren't on the list: fetched (and cached) only for the sorts that use them.
    val listView by app.settings.listView.collectAsState()
    // List rows show air dates and aired episodes too, so they need the dates as well.
    val needDates = sort.needsDates || listView
    val dates by produceState(emptyMap<Int, ShowDates>(), needDates, inTab.map { it.animeId }.sorted()) {
        if (needDates && inTab.isNotEmpty()) value = runCatching { app.catalog.datesFor(inTab.map { it.animeId }) }.getOrDefault(emptyMap())
    }
    // Shows moved to the top come first (latest move first), then the rest in the chosen sort.
    val entries = inTab.sortedFor(sort, dates, com.ricky.kanbu.ui.components.LocalTitleLanguage.current)
        .sortedByDescending { pinned[it.animeId] ?: 0L }
    val titles = HOME_TABS.map { s -> "${if (s == ListStatus.PLANNED) "Plan to watch" else s.label} (${all.count { it.status == s.key }})" } +
        "All (${all.size})"

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Home") {
            IconButton(onClick = {
                // Refresh syncs with MyAnimeList: signed out, say so instead of jumping to Settings.
                if (!loggedIn) { signInPrompt = true; return@IconButton }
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
        // Swipe sideways on the content to change tab.
        Column(Modifier.fillMaxSize().swipeTabs(titles.size, tab) { tab = it }) {
            ListSearchBar(onSearchList)

            when {
                all.isEmpty() && !loggedIn -> EmptyState(
                    "",
                    "With a MyAnimeList account you can keep track of what you are watching, receive recommendations and more!",
                    action = "Login",
                    onAction = onSettings,
                )
                entries.isEmpty() -> EmptyState(
                    "",
                    if (status == null) "Nothing here yet. Shows you add to your list show up here."
                    else "Nothing here yet. Shows you mark as ${status.label.lowercase()} show up here.",
                )
                else -> CardGrid(entries, key = { it.animeId }) { entry ->
                    CoverCard(
                        title = entry.titles().shown(),
                        imageUrl = entry.imageUrl,
                        onClick = { onOpenAnime(entry.animeId) },
                        onLongClick = entry.titles().shown().let { t -> { animeMenu(MenuTarget(entry.animeId, t)) } },
                        width = null,
                        type = entry.type,
                        bottomBadge = if (entry.airing) CardBadge("Airing", Kanbu.Accent) else null,
                        score = entry.score.takeIf { it > 0 }?.toString(),
                        footer = com.ricky.kanbu.ui.components.episodeFooter(entry.watched, entry.totalEpisodes),
                        dates = dates[entry.animeId]?.takeIf { it.start != null || it.end != null }?.let {
                            "${com.ricky.kanbu.ui.components.formatYmd(it.start)} - ${com.ricky.kanbu.ui.components.formatYmd(it.end)}"
                        },
                        listFooter = listEpisodes(entry, dates[entry.animeId]?.aired),
                        progress = entry.totalEpisodes?.takeIf { it > 0 }?.let { entry.watched.toFloat() / it },
                    )
                }
            }
        }
    }

    if (signInPrompt) {
        AlertDialog(
            onDismissRequest = { signInPrompt = false },
            containerColor = Kanbu.Card,
            title = { Text("Sign in to sync", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("Refresh syncs your list with MyAnimeList. Sign in with MyAnimeList to bring in your list and keep it up to date.", color = Kanbu.Text) },
            confirmButton = {
                TextButton(onClick = { signInPrompt = false; onSettings() }) { Text("LOGIN TO MAL", color = Kanbu.Accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { signInPrompt = false }) { Text("Not now", color = Kanbu.TextDim) } },
        )
    }

    if (sortDialog) {
        var picked by remember { mutableStateOf(sort) }
        AlertDialog(
            onDismissRequest = { sortDialog = false },
            containerColor = Kanbu.Card,
            title = { Text("Select a sort order", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    HomeSort.entries.forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = s }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(s == picked, { picked = s }, colors = RadioButtonDefaults.colors(selectedColor = Kanbu.Accent, unselectedColor = Kanbu.Text))
                            Spacer(Modifier.width(12.dp))
                            Text(s.label, color = Kanbu.Text, fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sort = picked; app.settings.homeSort = picked.name; sortDialog = false }) {
                    Text("SAVE", color = Kanbu.Accent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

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
