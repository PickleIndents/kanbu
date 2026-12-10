@file:OptIn(ExperimentalLayoutApi::class)

package com.ricky.kanbu.ui.screens

import com.ricky.kanbu.ui.components.swipeTabs
import com.ricky.kanbu.ui.components.MenuTarget
import com.ricky.kanbu.ui.components.AnimeMenuKind
import com.ricky.kanbu.ui.components.rememberAnimeMenu
import com.ricky.kanbu.ui.components.shown
import com.ricky.kanbu.data.titles
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.ui.components.CardBadge
import com.ricky.kanbu.ui.components.CardGrid
import com.ricky.kanbu.ui.components.CoverCard
import com.ricky.kanbu.ui.components.CoverRow
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.ErrorBox
import com.ricky.kanbu.ui.components.KanbuTabs
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.Load
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.LoadingBox
import com.ricky.kanbu.ui.components.OutlineChip
import com.ricky.kanbu.ui.components.SectionCard
import com.ricky.kanbu.ui.components.formatScore
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.components.timeAgo
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

/** The genres AniList lets you filter by. */
private val BASE_GENRES = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music",
    "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)

/** Hentai only appears with Settings → Adult content on. */
val GENRES: List<String>
    get() = if (com.ricky.kanbu.data.ContentFilter.showAdult) BASE_GENRES + "Hentai" else BASE_GENRES

/** AniList tags (MAL counted these as genres). */
val DEMOGRAPHICS = listOf("Shounen", "Seinen", "Shoujo", "Josei", "Kids")

/** AniList keeps these as tags, MAL as genres/themes. */
val THEMES = listOf(
    "Isekai", "Reincarnation", "School", "Iyashikei", "Cute Girls Doing Cute Things", "Super Power", "Martial Arts",
    "Magic", "Military", "Survival", "Revenge", "Time Loop", "Time Manipulation", "Video Games", "Virtual World",
    "Dungeon", "Cultivation", "Death Game", "Battle Royale", "Post-Apocalyptic", "Space", "Cyberpunk", "Mythology",
    "Gods", "Demons", "Vampire", "Zombie", "Kaiju", "Robots", "Samurai", "Ninja", "Swordplay", "Assassins",
    "Detective", "Historical", "Idol", "Band", "Food", "Work", "Coming of Age", "Found Family", "Tragedy",
    "Love Triangle", "Female Harem", "Male Harem", "Yuri", "Boys' Love", "Delinquents", "Chuunibyou", "Kemonomimi", "Pirates",
)

val SPORTS = listOf("Basketball", "Volleyball", "Baseball", "Football")

/** Lists the list screen knows how to load; Discover's Categories tab links to these. */
val CATEGORIES = listOf(
    "season" to "This Season",
    "airing" to "Top Airing",
    "tv" to "Top TV Series",
    "movies" to "Top Movies",
    "popular" to "Most Popular",
    "top" to "Top Rated of All Time",
    "upcoming" to "Upcoming",
)

private val TOP_CHIPS = listOf("tv" to "TV", "upcoming" to "Upcoming", "airing" to "Airing", "movies" to "Movies")

/** Retro tab: decades by their first year. */
private val DECADES = listOf(1960, 1970, 1980, 1990, 2000)

@Composable
fun DiscoverScreen(
    onOpenAnime: (Int) -> Unit,
    onSearch: () -> Unit,
    onOpenList: (kind: String, arg: String) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Discover") {
            IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, "Search", tint = Color.White, modifier = Modifier.size(28.dp)) }
        }
        KanbuTabs(listOf("Shows", "Seasonal", "Genres", "Retro", "Categories"), tab, { tab = it })
        // Swipe sideways on the content to change tab.
        Column(Modifier.fillMaxSize().swipeTabs(5, tab) { tab = it }) {
            when (tab) {
                0 -> ShowsTab(onOpenAnime, onOpenList)
                1 -> SeasonalContent(onOpenAnime)
                2 -> GenresTab(onOpenAnime, onOpenList)
                3 -> RetroTab(onOpenAnime, onOpenList)
                else -> CategoriesTab(onOpenList)
            }
        }
    }
}

@Composable
private fun ShowsTab(onOpenAnime: (Int) -> Unit, onOpenList: (String, String) -> Unit) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val onList = library.associateBy { it.animeId }
    var topKind by rememberSaveable { mutableStateOf("tv") }

    val top = rememberLoad(topKind) { loadKind(app.catalog, topKind) }
    val season = rememberLoad("season") { app.catalog.seasonNow() }
    val popular = rememberLoad("popular") { app.catalog.popular() }
    val recent = rememberLoad("recent") { app.catalog.recentlyAired() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
        SectionCard("Top Anime", titleSize = DISCOVER_HEADING, link = "View All", onLink = { onOpenList(topKind, "") }) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TOP_CHIPS.forEach { (kind, label) -> OutlineChip(label, { topKind = kind }, selected = kind == topKind) }
            }
            Spacer(Modifier.height(10.dp))
            AnimeRow(top, onList, onOpenAnime, showType = true)
        }
        SectionCard("Current Season", titleSize = DISCOVER_HEADING, link = "View All", onLink = { onOpenList("season", "") }) {
            AnimeRow(season, onList, onOpenAnime)
        }
        SectionCard("Being Watched", titleSize = DISCOVER_HEADING, link = "View All", onLink = { onOpenList("popular", "") }) {
            AnimeRow(popular, onList, onOpenAnime)
        }
        SectionCard("Recently Released", titleSize = DISCOVER_HEADING, link = "View All", onLink = { onOpenList("recent", "") }) {
            when (val l = recent.load) {
                Load.Loading -> LoadingBox()
                is Load.Err -> ErrorBox(l.message, recent.retry)
                is Load.Ok -> CoverRow(l.value, key = { it.anime.malId }) { ep ->
                    CoverCard(
                        title = ep.anime.titles().shown(),
                        imageUrl = ep.anime.imageUrl,
                        onClick = { onOpenAnime(ep.anime.malId) },
                        onLongClick = ep.anime.titles().shown().let { t -> { animeMenu(MenuTarget(ep.anime.malId, t, ep.anime)) } },
                        width = DISCOVER_CARD_WIDTH,
                        badge = CardBadge(timeAgo(ep.airedAt)),
                        type = ep.anime.type,
                        footer = "EP ${ep.episode}",
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Discover's rows use bigger covers than the 105dp default elsewhere. */
private val DISCOVER_CARD_WIDTH = 125.dp

@Composable
private fun AnimeRow(
    state: com.ricky.kanbu.ui.components.LoadState<List<Anime>>,
    onList: Map<Int, LibraryEntry>,
    onOpenAnime: (Int) -> Unit,
    showType: Boolean = false,
) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    when (val l = state.load) {
        Load.Loading -> LoadingBox()
        is Load.Err -> ErrorBox(l.message, state.retry)
        is Load.Ok -> CoverRow(l.value.take(20), key = { it.malId }) { a ->
            val entry = onList[a.malId]
            CoverCard(
                title = a.titles().shown(),
                imageUrl = a.imageUrl,
                onClick = { onOpenAnime(a.malId) },
                onLongClick = a.titles().shown().let { t -> { animeMenu(MenuTarget(a.malId, t, a)) } },
                width = DISCOVER_CARD_WIDTH,
                type = a.type,
                bottomBadge = entry?.let { ListStatus.of(it.status).let { s -> CardBadge(s.label, Kanbu.statusColor(s)) } },
                score = formatScore(a.score),
            )
        }
    }
}

/** Each genre's row loads only when it scrolls into view. */
@Composable
private fun GenresTab(onOpenAnime: (Int) -> Unit, onOpenList: (String, String) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val onList = library.associateBy { it.animeId }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
        item(key = "h-genres") { GroupHeader("Genres") }
        items(GENRES, key = { "g-$it" }) { genre ->
            val state = rememberLoad("genre", genre) { app.catalog.byGenre(genre).distinctBy { it.malId } }
            SectionCard(genre, titleSize = DISCOVER_HEADING, link = "View All", onLink = { onOpenList("genre", genre) }) {
                AnimeRow(state, onList, onOpenAnime, showType = true)
            }
        }
        listOf("Demographics" to DEMOGRAPHICS, "Themes" to THEMES, "Sports" to SPORTS).forEach { (group, tags) ->
            item(key = "h-$group") { GroupHeader(group) }
            items(tags, key = { "t-$it" }) { tag ->
                val state = rememberLoad("tag", tag) { app.catalog.byTag(tag).distinctBy { it.malId } }
                SectionCard(tag, titleSize = DISCOVER_HEADING, link = "View All", onLink = { onOpenList("tag", tag) }) {
                    AnimeRow(state, onList, onOpenAnime, showType = true)
                }
            }
        }
    }
}

/** One section per decade: its best-rated shows, oldest decade first. */
@Composable
private fun RetroTab(onOpenAnime: (Int) -> Unit, onOpenList: (String, String) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val onList = library.associateBy { it.animeId }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
        items(DECADES, key = { "d-$it" }) { decade ->
            val state = rememberLoad("decade", decade) { app.catalog.decade(decade).distinctBy { it.malId } }
            SectionCard("${decade}s", titleSize = DISCOVER_HEADING, link = "View All", onLink = { onOpenList("decade", decade.toString()) }) {
                AnimeRow(state, onList, onOpenAnime, showType = true)
            }
        }
    }
}

@Composable
private fun CategoriesTab(onOpenList: (String, String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
        items(CATEGORIES) { (kind, label) ->
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .background(Kanbu.Card).clickable { onOpenList(kind, "") }.padding(horizontal = 16.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Kanbu.TextDim)
            }
        }
    }
}

/** Section titles on Discover: a step down from the 22sp used elsewhere. */
private val DISCOVER_HEADING = 19.sp

@Composable
private fun GroupHeader(text: String) {
    Text(
        text.uppercase(), color = Kanbu.TextDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
fun AnimeGrid(
    list: List<Anime>,
    library: Map<Int, LibraryEntry>,
    onOpenAnime: (Int) -> Unit,
    /** Given (Advanced Search), a long press asks between adding to Plan to Watch and Not Interested; marked shows are dimmed. */
    notInterested: Set<Int>? = null,
    onToggleNotInterested: (Anime) -> Unit = {},
) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    var asking by remember { mutableStateOf<Anime?>(null) }
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    CardGrid(list, key = { it.malId }) { anime ->
        val entry = library[anime.malId]
        val hidden = notInterested != null && anime.malId in notInterested
        CoverCard(
            title = anime.titles().shown(),
            imageUrl = anime.imageUrl,
            onClick = { onOpenAnime(anime.malId) },
            onLongClick = anime.titles().shown().let { t -> { if (notInterested != null) asking = anime else animeMenu(MenuTarget(anime.malId, t, anime)) } },
            modifier = if (hidden) Modifier.alpha(0.4f) else Modifier,
            width = null,
            type = anime.type,
            bottomBadge = entry?.let { ListStatus.of(it.status).let { s -> CardBadge(s.label, Kanbu.statusColor(s)) } },
            score = formatScore(anime.score),
        )
    }
    asking?.let { anime ->
        val title = anime.titles().shown()
        val marked = notInterested?.contains(anime.malId) == true
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { asking = null },
            containerColor = Kanbu.Card,
            title = { Text("Pick an Action", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(
                        "Open" to { onOpenAnime(anime.malId) },
                        (if (library.containsKey(anime.malId)) "Already In Your Library" else "Add To Plan to Watch") to { animeMenu(MenuTarget(anime.malId, title, anime)) },
                        (if (marked) "Interested Again" else "Not Interested") to { onToggleNotInterested(anime) },
                    ).forEach { (label, action) ->
                        Text(label, color = Kanbu.Text, fontSize = 17.sp,
                            modifier = Modifier.fillMaxWidth().clickable { haptics.tick(); asking = null; action() }.padding(vertical = 12.dp))
                    }
                }
            },
            confirmButton = {},
        )
    }
}

suspend fun loadKind(catalog: com.ricky.kanbu.data.Catalog, kind: String, arg: String = ""): List<Anime> = when (kind) {
    "season" -> catalog.seasonNow()
    "airing" -> catalog.topAiring()
    "tv" -> catalog.topTv()
    "movies" -> catalog.topMovies()
    "popular" -> catalog.popular()
    "upcoming" -> catalog.upcoming()
    "genre" -> catalog.byGenre(arg)
    "tag" -> catalog.byTag(arg)
    "studio" -> catalog.byStudio(arg)
    "decade" -> catalog.decade(arg.toIntOrNull() ?: 1990)
    else -> catalog.topAllTime()
}.distinctBy { it.malId }

fun kindTitle(kind: String, arg: String): String =
    if (kind == "genre" || kind == "tag" || kind == "studio") arg else if (kind == "decade") "${arg}s Anime" else if (kind == "bookmarks") "Bookmarks" else CATEGORIES.firstOrNull { it.first == kind }?.second ?: "Anime"

@Composable
fun AnimeListScreen(kind: String, arg: String, onBack: () -> Unit, onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    if (kind == "bookmarks") {
        val bookmarks by app.settings.bookmarks.collectAsState()
        Column(Modifier.fillMaxSize()) {
            KanbuTopBar("Bookmarks", onBack = onBack)
            if (bookmarks.isEmpty()) EmptyState("No bookmarks yet", "Tap Bookmark on an anime's page to save it here.")
            else AnimeGrid(bookmarks, library.associateBy { it.animeId }, onOpenAnime)
        }
        return
    }
    val state = rememberLoad(kind, arg) { loadKind(app.catalog, kind, arg) }
    Column(Modifier.fillMaxSize()) {
        KanbuTopBar(kindTitle(kind, arg), onBack = onBack)
        Box(Modifier.fillMaxSize()) {
            LoadContent(state, fullScreen = true) { first ->
                if (kind != "studio") PagedAnimeGrid(first, kind, arg, library.associateBy { it.animeId }, onOpenAnime)
                else AnimeGrid(first, library.associateBy { it.animeId }, onOpenAnime)
            }
        }
    }
}

/** "View all" from an anime page's Recommendations: a grid that keeps fetching pages, skipping shows you've completed. */
@Composable
fun AnimeRecsScreen(animeId: Int, onBack: () -> Unit, onOpenAnime: (Int) -> Unit) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val byId = remember(library) { library.associateBy { it.animeId } }
    var showCompleted by rememberSaveable { mutableStateOf(false) }
    val completed = remember(library, showCompleted) {
        // Planned, on-hold and dropped shows stay visible; only ones you've seen or are watching are hidden.
        if (showCompleted) emptySet()
        else library.filter { it.status == ListStatus.COMPLETED.key || it.status == ListStatus.WATCHING.key }.map { it.animeId }.toSet()
    }
    var all by remember(animeId) { mutableStateOf(emptyList<com.ricky.kanbu.data.jikan.Recommendation>()) }
    var nextPage by remember(animeId) { mutableStateOf(1) }
    var loading by remember(animeId) { mutableStateOf(false) }
    var ended by remember(animeId) { mutableStateOf(false) }
    var failed by remember(animeId) { mutableStateOf(false) }

    fun loadMore() {
        if (loading || ended) return
        loading = true
        failed = false
        scope.launch {
            // Keep fetching until a page adds something you'll see, or the source runs out,
            // so a page of completed or repeated shows doesn't stall the grid.
            while (!ended) {
                val result = runCatching { app.catalog.recommendationsPage(animeId, nextPage) }
                val page = result.getOrNull()
                if (page == null) { failed = true; break }
                nextPage++
                if (page.isEmpty()) { ended = true; break }
                val seen = all.map { it.entry.malId }.toSet()
                val fresh = page.filterNot { it.entry.malId in seen || it.entry.malId == animeId }
                all = all + fresh
                if (fresh.any { it.entry.malId !in completed }) break
            }
            loading = false
        }
    }
    androidx.compose.runtime.LaunchedEffect(animeId) { loadMore() }
    val shown = all.filterNot { it.entry.malId in completed }
    // Hiding completed shows can empty the grid; fetch more instead of sitting on a spinner.
    androidx.compose.runtime.LaunchedEffect(showCompleted, shown.isEmpty(), loading) {
        if (shown.isEmpty() && all.isNotEmpty() && !loading && !ended && !failed) loadMore()
    }

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Recommendations", onBack = onBack)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Kanbu.Divider))
        com.ricky.kanbu.ui.components.CheckboxBar("Hide Completed & Watching", !showCompleted, { showCompleted = !it })
        when {
            shown.isEmpty() && failed -> ErrorBox("Couldn't load recommendations", onRetry = { loadMore() })
            shown.isEmpty() && ended -> EmptyState("No recommendations", "Nothing to suggest for this show yet, apart from shows you've completed or are watching.")
            shown.isEmpty() -> com.ricky.kanbu.ui.components.ScreenLoader()
            else -> CardGrid(
                shown, key = { it.entry.malId },
                onEndReached = { if (!failed) loadMore() },
                footer = {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        when {
                            loading -> com.ricky.kanbu.ui.components.KanbuLoader(28.dp)
                            failed -> androidx.compose.material3.TextButton(onClick = { loadMore() }) { Text("Couldn't load more. Tap to retry", color = Kanbu.Accent) }
                            else -> {}
                        }
                    }
                },
            ) { rec ->
                val entry = byId[rec.entry.malId]
                CoverCard(
                    title = rec.entry.titles().shown(),
                    imageUrl = rec.entry.imageUrl,
                    onClick = { onOpenAnime(rec.entry.malId) },
                    onLongClick = rec.entry.titles().shown().let { t -> { animeMenu(MenuTarget(rec.entry.malId, t)) } },
                    type = rec.entry.type,
                    width = null,
                    bottomBadge = entry?.let { ListStatus.of(it.status).let { s -> CardBadge(s.label, Kanbu.statusColor(s)) } },
                )
            }
        }
    }
}

/** "View All" from Discover's Recently Released: two weeks of new episodes, newest first, loading more as you scroll. */
@Composable
fun RecentlyAiredScreen(onBack: () -> Unit, onOpenAnime: (Int) -> Unit) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var all by remember { mutableStateOf(emptyList<com.ricky.kanbu.data.anilist.AiredEpisode>()) }
    var nextPage by remember { mutableStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun loadMore() {
        if (loading || ended) return
        loading = true
        failed = false
        scope.launch {
            // One card per show (its newest episode, which an earlier page already has); skip pages with nothing new.
            while (!ended) {
                val page = runCatching { app.catalog.recentlyAiredPage(nextPage) }.getOrNull()
                if (page == null) { failed = true; break }
                nextPage++
                if (page.isEmpty()) { ended = true; break }
                val seen = all.map { it.anime.malId }.toSet()
                val fresh = page.filterNot { it.anime.malId in seen }
                all = all + fresh
                if (fresh.isNotEmpty()) break
            }
            loading = false
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { loadMore() }

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Recently Released", onBack = onBack)
        when {
            all.isEmpty() && failed -> ErrorBox("Couldn't load recent episodes", onRetry = { loadMore() })
            all.isEmpty() && ended -> EmptyState("Nothing new", "No episodes aired in the last two weeks.")
            all.isEmpty() -> com.ricky.kanbu.ui.components.ScreenLoader()
            else -> CardGrid(
                all, key = { it.anime.malId },
                onEndReached = { if (!failed) loadMore() },
                footer = { PagingFooter(loading, failed) { loadMore() } },
            ) { ep ->
                CoverCard(
                    title = ep.anime.titles().shown(),
                    imageUrl = ep.anime.imageUrl,
                    onClick = { onOpenAnime(ep.anime.malId) },
                    onLongClick = ep.anime.titles().shown().let { t -> { animeMenu(MenuTarget(ep.anime.malId, t, ep.anime)) } },
                    width = null,
                    badge = CardBadge(timeAgo(ep.airedAt)),
                    type = ep.anime.type,
                    footer = "EP ${ep.episode}",
                )
            }
        }
    }
}

@Composable
private fun PagingFooter(loading: Boolean, failed: Boolean, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        when {
            loading -> com.ricky.kanbu.ui.components.KanbuLoader(28.dp)
            failed -> androidx.compose.material3.TextButton(onClick = onRetry) { Text("Couldn't load more. Tap to retry", color = Kanbu.Accent) }
            else -> {}
        }
    }
}

/** Genre and tag lists: starts from the first page and fetches the next AniList page as you near the bottom. */
@Composable
private fun PagedAnimeGrid(first: List<Anime>, kind: String, arg: String, library: Map<Int, LibraryEntry>, onOpenAnime: (Int) -> Unit) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var list by remember(first) { mutableStateOf(first) }
    var nextPage by remember(first) { mutableStateOf(2) }
    var loading by remember(first) { mutableStateOf(false) }
    var ended by remember(first) { mutableStateOf(first.isEmpty()) }
    var failed by remember(first) { mutableStateOf(false) }

    fun loadMore() {
        if (loading || ended) return
        loading = true
        failed = false
        scope.launch {
            // Skip past pages that only repeat shows already listed, so the grid never stalls.
            while (!ended) {
                val page = runCatching { app.catalog.listPage(kind, arg, nextPage) }.getOrNull()
                if (page == null) { failed = true; break }
                nextPage++
                if (page.isEmpty()) { ended = true; break }
                val seen = list.map { it.malId }.toSet()
                val fresh = page.filterNot { it.malId in seen }
                list = list + fresh
                if (fresh.isNotEmpty()) break
            }
            loading = false
        }
    }

    CardGrid(
        list, key = { it.malId },
        onEndReached = { if (!failed) loadMore() },
        footer = {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                when {
                    loading -> com.ricky.kanbu.ui.components.KanbuLoader(28.dp)
                    failed -> androidx.compose.material3.TextButton(onClick = { loadMore() }) { Text("Couldn't load more. Tap to retry", color = Kanbu.Accent) }
                    else -> {}
                }
            }
        },
    ) { anime ->
        val entry = library[anime.malId]
        CoverCard(
            title = anime.titles().shown(),
            imageUrl = anime.imageUrl,
            onClick = { onOpenAnime(anime.malId) },
            onLongClick = anime.titles().shown().let { t -> { animeMenu(MenuTarget(anime.malId, t, anime)) } },
            width = null,
            type = anime.type,
            bottomBadge = entry?.let { ListStatus.of(it.status).let { s -> CardBadge(s.label, Kanbu.statusColor(s)) } },
            score = formatScore(anime.score),
        )
    }
}
