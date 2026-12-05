@file:OptIn(ExperimentalLayoutApi::class)

package com.ricky.kanbu.ui.screens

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

/** AniList's genre list (the ones it lets you filter by). */
private val BASE_GENRES = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music",
    "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)

/** AniList's genres; Hentai only appears with Settings → Adult content on. */
val GENRES: List<String>
    get() = if (com.ricky.kanbu.data.ContentFilter.showAdult) BASE_GENRES + "Hentai" else BASE_GENRES

/** AniList tags for who a show is aimed at (MAL counted these as genres). */
val DEMOGRAPHICS = listOf("Shounen", "Seinen", "Shoujo", "Josei", "Kids")

/** Popular anime themes; AniList keeps these as tags, MAL as genres/themes. */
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

@Composable
fun DiscoverScreen(
    onOpenAnime: (Int) -> Unit,
    onSearch: () -> Unit,
    onOpenList: (kind: String, arg: String) -> Unit,
    onSettings: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Discover") {
            IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, "Search", tint = Color.White, modifier = Modifier.size(28.dp)) }
        }
        KanbuTabs(listOf("Shows", "Genres", "Categories", "Characters"), tab, { tab = it })
        when (tab) {
            0 -> ShowsTab(onOpenAnime, onOpenList)
            1 -> GenresTab(onOpenAnime, onOpenList)
            2 -> CategoriesTab(onOpenList)
            else -> TopCharactersTab(onOpenAnime, onSettings)
        }
    }
}

@Composable
private fun ShowsTab(onOpenAnime: (Int) -> Unit, onOpenList: (String, String) -> Unit) {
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
        SectionCard("Top Anime", link = "View All", onLink = { onOpenList(topKind, "") }) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TOP_CHIPS.forEach { (kind, label) -> OutlineChip(label, { topKind = kind }, selected = kind == topKind) }
            }
            Spacer(Modifier.height(10.dp))
            AnimeRow(top, onList, onOpenAnime, showType = true)
        }
        SectionCard("Current Season", link = "View All", onLink = { onOpenList("season", "") }) {
            AnimeRow(season, onList, onOpenAnime)
        }
        SectionCard("Being Watched", link = "View All", onLink = { onOpenList("popular", "") }) {
            AnimeRow(popular, onList, onOpenAnime)
        }
        SectionCard("Discover Something") {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GENRES.forEach { g -> OutlineChip(g, { onOpenList("genre", g) }, small = true) }
            }
        }
        SectionCard("Recently Released") {
            when (val l = recent.load) {
                Load.Loading -> LoadingBox()
                is Load.Err -> ErrorBox(l.message, recent.retry)
                is Load.Ok -> CoverRow(l.value, key = { it.anime.malId }) { ep ->
                    CoverCard(
                        title = ep.anime.titles().shown(),
                        imageUrl = ep.anime.imageUrl,
                        onClick = { onOpenAnime(ep.anime.malId) },
                        badge = CardBadge(timeAgo(ep.airedAt)),
                        footer = "EP ${ep.episode}",
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** A row of cover cards that shows loading / error inside the section. */
@Composable
private fun AnimeRow(
    state: com.ricky.kanbu.ui.components.LoadState<List<Anime>>,
    onList: Map<Int, LibraryEntry>,
    onOpenAnime: (Int) -> Unit,
    showType: Boolean = false,
) {
    when (val l = state.load) {
        Load.Loading -> LoadingBox()
        is Load.Err -> ErrorBox(l.message, state.retry)
        is Load.Ok -> CoverRow(l.value.take(20), key = { it.malId }) { a ->
            val entry = onList[a.malId]
            CoverCard(
                title = a.titles().shown(),
                imageUrl = a.imageUrl,
                onClick = { onOpenAnime(a.malId) },
                badge = if (showType && a.type != null) CardBadge(a.type) else null,
                bottomBadge = entry?.let { ListStatus.of(it.status).let { s -> CardBadge(s.label, Kanbu.statusColor(s)) } },
                score = formatScore(a.score),
            )
        }
    }
}

/** One slider per genre: the genre's most popular shows, loaded when the row scrolls into view. */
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
            SectionCard(genre, link = "View All", onLink = { onOpenList("genre", genre) }) {
                AnimeRow(state, onList, onOpenAnime, showType = true)
            }
        }
        listOf("Demographics" to DEMOGRAPHICS, "Themes" to THEMES, "Sports" to SPORTS).forEach { (group, tags) ->
            item(key = "h-$group") { GroupHeader(group) }
            items(tags, key = { "t-$it" }) { tag ->
                val state = rememberLoad("tag", tag) { app.catalog.byTag(tag).distinctBy { it.malId } }
                SectionCard(tag, link = "View All", onLink = { onOpenList("tag", tag) }) {
                    AnimeRow(state, onList, onOpenAnime, showType = true)
                }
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

/** Group title between slider sections on the Genres tab. */
@Composable
private fun GroupHeader(text: String) {
    Text(
        text.uppercase(), color = Kanbu.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
    )
}

/** Kanon's "top waifus": the characters Kanbu users favourite most, from the sync server. */
@Composable
private fun TopCharactersTab(onOpenAnime: (Int) -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val loggedIn by app.auth.loggedIn.collectAsState()
    val syncState by app.sync.state.collectAsState()
    if (!loggedIn || !syncState.enabled) {
        EmptyState("", "Sign in with MyAnimeList and turn on sync to see the characters Kanbu users love most.", action = "Login", onAction = onSettings)
        return
    }
    val top = rememberLoad("top-characters") { app.sync.topFavorites(25) }
    LoadContent(top) { list ->
        if (list.isEmpty()) EmptyState("", "Nobody has favourited a character yet.")
        else CardGrid(list, key = { it.characterId }) { c ->
            CoverCard(
                title = c.name,
                imageUrl = c.imageUrl,
                onClick = { if (c.animeId > 0) onOpenAnime(c.animeId) },
                width = null,
                badge = CardBadge("♥ ${c.favoritedBy}", Kanbu.Heart),
                footer = c.animeTitle,
            )
        }
    }
}

/** Grid of shows for search results and list screens. */
@Composable
fun AnimeGrid(list: List<Anime>, library: Map<Int, LibraryEntry>, onOpenAnime: (Int) -> Unit) {
    CardGrid(list, key = { it.malId }) { anime ->
        val entry = library[anime.malId]
        CoverCard(
            title = anime.titles().shown(),
            imageUrl = anime.imageUrl,
            onClick = { onOpenAnime(anime.malId) },
            width = null,
            badge = anime.type?.let { CardBadge(it) },
            bottomBadge = entry?.let { ListStatus.of(it.status).let { s -> CardBadge(s.label, Kanbu.statusColor(s)) } },
            score = formatScore(anime.score),
        )
    }
}

/** Loads one of the list kinds used by chips, categories and "View All". */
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
    else -> catalog.topAllTime()
}.distinctBy { it.malId }

fun kindTitle(kind: String, arg: String): String =
    if (kind == "genre" || kind == "tag" || kind == "studio") arg else if (kind == "bookmarks") "Bookmarks" else CATEGORIES.firstOrNull { it.first == kind }?.second ?: "Anime"

/** Full-screen list for "View All", categories, genres and seasonal anime. */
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
            LoadContent(state) { list -> AnimeGrid(list, library.associateBy { it.animeId }, onOpenAnime) }
        }
    }
}
