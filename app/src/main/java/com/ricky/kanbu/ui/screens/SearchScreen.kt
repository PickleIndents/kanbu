@file:OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.combinedClickable
import com.ricky.kanbu.ui.components.MenuTarget
import com.ricky.kanbu.ui.components.AnimeMenuKind
import com.ricky.kanbu.ui.components.rememberAnimeMenu
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.OutlinedTextField
import com.ricky.kanbu.ui.components.TitleInfoButton
import com.ricky.kanbu.ui.components.shown
import com.ricky.kanbu.data.titles
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.anilist.SearchFilter
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.AnimeRef
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.ui.components.CardBadge
import com.ricky.kanbu.ui.components.CardGrid
import com.ricky.kanbu.ui.components.CoverCard
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.Load
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.LoadingBox
import com.ricky.kanbu.ui.components.ToolbarTextAction
import com.ricky.kanbu.ui.components.formatScore
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class SearchMode(val label: String, val route: String) {
    TITLE("By Title", "search"),
    FILTERS("Using Search Filters", "advsearch"),
    SEASON("By Season", "seasonal"),
    RECOMMENDATIONS("See Recommendations", "recs"),
}

@Composable
fun SearchScreen(onOpenAnime: (Int) -> Unit, onBack: () -> Unit = {}, onOpenGenre: (String) -> Unit = {}, initialQuery: String = "") {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var text by rememberSaveable { mutableStateOf(initialQuery) }
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var hideAdded by remember { mutableStateOf(app.settings.hideAddedInSearch) }
    val setHideAdded: (Boolean) -> Unit = { hideAdded = it; app.settings.hideAddedInSearch = it }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val onList = library.associateBy { it.animeId }

    LaunchedEffect(Unit) { if (query.isBlank()) runCatching { focusRequester.requestFocus() } }
    LaunchedEffect(text) {
        delay(600)
        if (text.trim().length >= 3) query = text.trim()
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(56.dp).background(Kanbu.Background), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Kanbu.Accent) }
            TextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                placeholder = { Text("Search", color = Kanbu.TextDim, fontSize = 18.sp) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (text.isNotBlank()) query = text.trim(); focus.clearFocus() }),
                trailingIcon = {
                    if (text.isNotEmpty()) IconButton(onClick = { text = ""; query = "" }) { Icon(Icons.Filled.Close, "Clear", tint = Color.White) }
                    else Icon(Icons.Filled.Search, null, tint = Color.White)
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = Kanbu.Accent,
                ),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Kanbu.Divider))
        com.ricky.kanbu.ui.components.CheckboxBar("Hide Already Added", hideAdded, setHideAdded)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 5.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GENRES.forEach { g -> FilledPill(g) { onOpenGenre(g) } }
        }

        if (query.isBlank()) {
            Text(
                "Use the search button to look for Anime on AniList and MyAnimeList",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
            )
        } else {
            val state = rememberLoad(query) { app.catalog.search(query).distinctBy { it.malId } }
            LoadContent(state) { all ->
                val list = if (hideAdded) all.filter { it.malId !in onList } else all
                if (list.isEmpty()) {
                    EmptyState("", if (all.isEmpty()) "Nothing matched \"$query\". Try another spelling or the Japanese title." else "Everything that matched is already on your list.")
                } else {
                    LazyColumn(contentPadding = PaddingValues(start = 9.dp, end = 9.dp, top = 6.dp, bottom = 16.dp)) {
                        items(list, key = { it.malId }) { anime ->
                            SearchResultRow(
                                anime = anime,
                                entry = onList[anime.malId],
                                onAdd = {
                                    scope.launch {
                                        app.library.add(anime, ListStatus.PLANNED)
                                        Toast.makeText(context, "Added to Plan to Watch", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onInfo = { onOpenAnime(anime.malId) },
                                onLongClick = anime.titles().shown().let { t -> { animeMenu(MenuTarget(anime.malId, t, anime)) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilledPill(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(34.dp).clip(RoundedCornerShape(4.dp)).border(2.dp, Kanbu.Accent, RoundedCornerShape(4.dp)).clickable(onClick = onClick)
            .padding(horizontal = if (icon != null) 10.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
        }
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun SearchResultRow(anime: Anime, entry: LibraryEntry?, onAdd: () -> Unit, onInfo: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Column(Modifier.padding(vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Kanbu.Card)) {
        Row(Modifier.fillMaxWidth().combinedClickable(onClick = onInfo, onLongClick = com.ricky.kanbu.ui.components.withLongPressHaptic(onLongClick)).padding(5.dp)) {
            AsyncImage(
                anime.imageUrl, null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(90.dp, 120.dp).clip(RoundedCornerShape(2.dp)).background(Kanbu.CardRaised),
            )
            Column(Modifier.weight(1f).height(120.dp).padding(start = 8.dp, top = 4.dp, end = 4.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(anime.titles().shown(), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp, modifier = Modifier.weight(1f))
                    TitleInfoButton(anime.titles(), size = 18.dp)
                }
                Spacer(Modifier.height(3.dp))
                val eps = anime.episodes?.toString() ?: "?"
                Text(
                    "Score: ${formatScore(anime.score) ?: "-"} | ${anime.type ?: "?"} ${eps}eps",
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                Text(anime.synopsis.orEmpty(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
            }
        }
        Row(Modifier.fillMaxWidth().height(34.dp).background(Kanbu.Primary)) {
            if (entry != null) {
                BarButton(Icons.Filled.Check, ListStatus.of(entry.status).label, Modifier.weight(1f), onClick = onInfo)
            } else {
                BarButton(Icons.Filled.AddBox, "Add to Profile", Modifier.weight(1f), onClick = onAdd)
            }
            BarButton(Icons.Filled.Info, "More Info", Modifier.weight(1f), onClick = onInfo)
        }
    }
}

@Composable
private fun BarButton(icon: ImageVector, text: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxHeight().clickable(onClick = onClick), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

private val SHOW_TYPES = listOf("TV" to "TV", "MOVIE" to "Movies", "SPECIAL" to "Specials", "OVA" to "OVA", "ONA" to "ONA")
private val MIN_SCORES = (9 downTo 1).toList()
private val START_YEARS = listOf(2025, 2020, 2015, 2010, 2005, 2000, 1995)
private val MIN_EPISODES = listOf(40, 20, 12)

@Composable
fun AdvancedSearchScreen(onBack: () -> Unit, onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    var filter by remember { mutableStateOf(SearchFilter()) }
    var open by rememberSaveable { mutableStateOf(true) }
    val state = rememberLoad(filter) { app.catalog.advancedSearch(filter).distinctBy { it.malId } }
    // Not Interested is kept on Kanbu's sync server: signed out, there's no option and nothing is hidden.
    val signedIn by app.auth.loggedIn.collectAsState()
    val notInterested = app.marks.hidden.collectAsState(initial = emptySet()).value.takeIf { signedIn }.orEmpty()
    val scope = rememberCoroutineScope()
    var hideNotInterested by remember { mutableStateOf(app.settings.hideNotInterested) }

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Advanced Anime Search", onBack = onBack) {
            IconButton(onClick = { open = !open }) { Icon(Icons.Filled.FilterList, "Filters", tint = Color.White, modifier = Modifier.size(28.dp)) }
        }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(bottom = 60.dp)) {
                Column(Modifier.fillMaxSize()) {
                    // Like Search's Hide Already Added: shows you marked Not Interested (long press) stay out unless unticked.
                    if (signedIn) com.ricky.kanbu.ui.components.CheckboxBar(
                        "Hide Not Interested${if (notInterested.isNotEmpty()) " (${notInterested.size})" else ""}", hideNotInterested,
                        { hideNotInterested = it; app.settings.hideNotInterested = it },
                    )
                    LoadContent(state) { all ->
                        val list = if (signedIn && hideNotInterested) all.filter { it.malId !in notInterested } else all
                        if (list.isEmpty()) EmptyState("", "Nothing matches these filters. Try removing one.")
                        else AnimeGrid(list, library.associateBy { it.animeId }, onOpenAnime, notInterested.takeIf { signedIn }) { anime ->
                            scope.launch {
                                val hidden = app.marks.toggleHidden(anime.malId, anime.title, anime.imageUrl)
                                Toast.makeText(context, if (hidden) "Marked Not Interested" else "Back in your results", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
            if (open) Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { open = false })
            FilterSheet(
                filter = filter,
                open = open,
                onToggle = { open = !open },
                onChange = { filter = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun FilterSheet(filter: SearchFilter, open: Boolean, onToggle: () -> Unit, onChange: (SearchFilter) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    Column(
        modifier.fillMaxWidth().background(Kanbu.Background).pointerInput(open) {
            var total = 0f
            detectVerticalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = { if ((total < -40 && !open) || (total > 40 && open)) onToggle() },
            ) { _, dy -> total += dy }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().height(60.dp).background(Kanbu.Accent).clickable(onClick = onToggle).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (open) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward, null, tint = Color.White, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(20.dp))
            Column {
                Text(if (filter.count > 0) "Filters (${filter.count})" else "Filters", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(if (open) "Swipe down to see the results" else "Swipe up to apply some filters", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        AnimatedVisibility(open) {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(start = 10.dp, end = 10.dp, bottom = 14.dp)) {
                FilterGroup("Show Type") {
                    SHOW_TYPES.forEach { (key, label) ->
                        FilterChip(label, key in filter.formats) {
                            onChange(filter.copy(formats = if (key in filter.formats) filter.formats - key else filter.formats + key))
                        }
                    }
                }
                FilterGroup("Minimum Score") {
                    MIN_SCORES.forEach { s -> FilterChip(s.toString(), filter.minScore == s) { onChange(filter.copy(minScore = if (filter.minScore == s) null else s)) } }
                }
                FilterGroup("Genres", scroll = false) {
                    GENRES.forEach { g ->
                        FilterChip(g, g in filter.genres, outlineOnly = true) { onChange(filter.copy(genres = if (g in filter.genres) filter.genres - g else filter.genres + g)) }
                    }
                }
                FilterGroup("Demographic") {
                    DEMOGRAPHICS.forEach { t ->
                        FilterChip(t, t in filter.tags) { onChange(filter.copy(tags = if (t in filter.tags) filter.tags - t else filter.tags + t)) }
                    }
                }
                FilterGroup("Themes", scroll = false) {
                    (THEMES + SPORTS).forEach { t ->
                        FilterChip(t, t in filter.tags) { onChange(filter.copy(tags = if (t in filter.tags) filter.tags - t else filter.tags + t)) }
                    }
                }
                FilterGroup("Start Year") {
                    START_YEARS.forEach { y -> FilterChip("$y+", filter.fromYear == y) { onChange(filter.copy(fromYear = if (filter.fromYear == y) null else y)) } }
                }
                FilterGroup("Minimum Episodes") {
                    MIN_EPISODES.forEach { n -> FilterChip(n.toString(), filter.minEpisodes == n) { onChange(filter.copy(minEpisodes = if (filter.minEpisodes == n) null else n)) } }
                }
                FilterGroup("Other Filters") {
                    // AniList doesn't record dubs, so this chip stays disabled.
                    FilterChip("Dub", selected = false, enabled = false) {
                        Toast.makeText(context, "AniList doesn't track which shows are dubbed", Toast.LENGTH_SHORT).show()
                    }
                    if (filter.count > 0) FilterChip("Clear all", false) { onChange(SearchFilter()) }
                }
            }
        }
    }
}

@Composable
private fun FilterGroup(title: String, scroll: Boolean = true, content: @Composable () -> Unit) {
    Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
    if (scroll) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}

@Composable
/** [outlineOnly] (genres): never filled; selected is a blue outline, unselected a grey one. */
private fun FilterChip(text: String, selected: Boolean, enabled: Boolean = true, outlineOnly: Boolean = false, onClick: () -> Unit) {
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    val border = when {
        !enabled -> Kanbu.NavInactive
        outlineOnly && !selected -> Kanbu.TextDim.copy(alpha = 0.5f)
        else -> Kanbu.Accent
    }
    Text(
        text,
        color = if (enabled) Color.White else Kanbu.NavInactive,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected && !outlineOnly) Kanbu.Accent else Color.Transparent)
            .border(2.dp, border, RoundedCornerShape(4.dp))
            .clickable { if (enabled) haptics.tick(); onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

private data class Season(val name: String, val year: Int) {
    val label get() = "${name.lowercase().replaceFirstChar { it.uppercase() }} $year"
}

private fun seasonOf(date: LocalDate) = Season(
    when (date.monthValue) { in 1..3 -> "WINTER"; in 4..6 -> "SPRING"; in 7..9 -> "SUMMER"; else -> "FALL" },
    date.year,
)

private val SEASON_NAMES = listOf("WINTER", "SPRING", "SUMMER", "FALL")

/** Next season, the current one, then every season back to FIRST_SEASON_YEAR (newest first). */
private fun seasonChoices(): List<Season> {
    val next = seasonOf(LocalDate.now().plusMonths(3))
    val nextKey = next.year * 4 + SEASON_NAMES.indexOf(next.name)
    return (next.year downTo FIRST_SEASON_YEAR).flatMap { y -> SEASON_NAMES.reversed().map { Season(it, y) } }
        .filter { it.year * 4 + SEASON_NAMES.indexOf(it.name) <= nextKey }
}

/** AniList has seasonal listings from about 1940; next year is in for announced shows. */
private const val FIRST_SEASON_YEAR = 1940

@Composable
fun SeasonalScreen(onBack: () -> Unit, onOpenAnime: (Int) -> Unit) = SeasonalContent(onOpenAnime, onBack = onBack)

/** The Seasonal page; inside Discover's tab ([onBack] null) it has no top bar and the genre filter sits by the season menu. */
@Composable
fun SeasonalContent(onOpenAnime: (Int) -> Unit, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val current = remember { seasonOf(LocalDate.now()) }
    val seasons = remember { seasonChoices() }
    var season by remember { mutableStateOf(current) }
    var genres by remember { mutableStateOf(emptySet<String>()) }
    var menu by remember { mutableStateOf(false) }
    var genreDialog by remember { mutableStateOf(false) }
    val state = rememberLoad(season, genres) { app.catalog.seasonal(season.name, season.year, genres).distinctBy { it.malId } }

    Column(Modifier.fillMaxSize()) {
        if (onBack != null) KanbuTopBar("Seasonal", onBack = onBack) {
            ToolbarTextAction(if (genres.isEmpty()) "Filter Genres" else "Genres (${genres.size})") { genreDialog = true }
        }
        // One menu of seasons ("Fall 2026", "Summer 2026"…) from next season back to FIRST_SEASON_YEAR, with a search box.
        Box(Modifier.fillMaxWidth().background(Kanbu.Card)) {
            Row(Modifier.clickable { menu = true }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (season == current) "Current Season" else season.label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Filled.ArrowDropDown, null, tint = Color.White)
            }
            if (onBack == null) Text(
                if (genres.isEmpty()) "Filter Genres" else "Genres (${genres.size})", color = Kanbu.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.CenterEnd).clickable { genreDialog = true }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            var query by remember(menu) { mutableStateOf("") }
            val shown = seasons.filter { query.isBlank() || query.trim().split(" ").all { w -> it.label.contains(w, ignoreCase = true) } }
            DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Kanbu.Card, modifier = Modifier.heightIn(max = 460.dp)) {
                // Type a year or season ("2016", "fall 2016"); Search picks the first match.
                com.ricky.kanbu.ui.components.KanbuSearchField(
                    value = query,
                    onValueChange = { query = it.take(20) },
                    placeholder = "Search year or season",
                    onSearch = { shown.firstOrNull()?.let { season = it; menu = false } },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).width(240.dp),
                )
                if (query.isBlank()) DropdownMenuItem(text = { Text("Current Season", color = Kanbu.Accent, fontWeight = FontWeight.SemiBold) }, onClick = { season = current; menu = false })
                if (shown.isEmpty()) Text("No season matches", color = Kanbu.TextDim, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                shown.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.label, color = if (s == season) Kanbu.Accent else Color.White, fontWeight = FontWeight.Medium) },
                        onClick = { season = s; menu = false },
                    )
                }
            }
        }
        LoadContent(state) { list ->
            if (list.isEmpty()) EmptyState("", "No shows found for ${season.label}${if (genres.isNotEmpty()) " with these genres" else ""}.")
            else AnimeGrid(list, library.associateBy { it.animeId }, onOpenAnime)
        }
    }

    if (genreDialog) GenrePickerDialog(genres, onDone = { genres = it; genreDialog = false }, onDismiss = { genreDialog = false })
}

@Composable
private fun GenrePickerDialog(selected: Set<String>, onDone: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kanbu.Card,
        shape = RoundedCornerShape(4.dp),
        title = { Text("Pick Genres", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(GENRES) { g ->
                    Row(
                        Modifier.fillMaxWidth().clickable { picked = if (g in picked) picked - g else picked + g },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(g in picked, { picked = if (g in picked) picked - g else picked + g },
                            colors = CheckboxDefaults.colors(checkedColor = Kanbu.Accent, checkmarkColor = Kanbu.Background, uncheckedColor = Kanbu.TextDim))
                        Text(g, color = Color.White, fontSize = 16.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(picked) }) { Text("OK", color = Kanbu.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { if (picked.isNotEmpty()) TextButton(onClick = { onDone(emptySet()) }) { Text("Clear", color = Kanbu.TextDim) } },
    )
}

private enum class RecSource(val label: String) {
    TOP("Your highest scores"),
    WATCHING("What you're watching"),
    COMPLETED("Shows you've completed"),
}

private data class RecPick(val ref: AnimeRef, val votes: Int, val because: String)

@Composable
fun RecommendationsScreen(onBack: () -> Unit, onOpenAnime: (Int) -> Unit, onSettings: () -> Unit) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    var source by rememberSaveable { mutableStateOf(RecSource.TOP) }
    var picker by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Recommendations", onBack = onBack) { ToolbarTextAction("Filter") { picker = true } }
        Text(
            "Based on ${source.label.replaceFirstChar { it.lowercase() }}. You can change this with Filter.",
            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val seeds = when (source) {
            RecSource.TOP -> library.filter { it.score > 0 }.sortedByDescending { it.score }.ifEmpty { library.sortedByDescending { it.updatedAt } }
            RecSource.WATCHING -> library.filter { it.status == ListStatus.WATCHING.key }.sortedByDescending { it.updatedAt }
            RecSource.COMPLETED -> library.filter { it.status == ListStatus.COMPLETED.key }.sortedByDescending { it.score }
        }.take(8)
        when {
            library.isEmpty() -> EmptyState(
                "", "Add a few shows to your list, or sign in with MyAnimeList, and recommendations based on them show up here.",
                action = "Login", onAction = onSettings,
            )
            seeds.isEmpty() -> EmptyState("", "Nothing in \"${source.label}\" yet. Pick another filter.")
            else -> {
                val onList = library.map { it.animeId }.toSet()
                val state = rememberLoad(source, seeds.map { it.animeId }) {
                    val tally = linkedMapOf<Int, RecPick>()
                    for (seed in seeds) {
                        val recs = runCatching { app.catalog.recommendations(seed.animeId) }.getOrDefault(emptyList())
                        recs.forEach { r ->
                            if (r.entry.malId in onList) return@forEach
                            val old = tally[r.entry.malId]
                            tally[r.entry.malId] = old?.copy(votes = old.votes + 1) ?: RecPick(r.entry, 1, seed.title)
                        }
                    }
                    if (tally.isEmpty()) throw IllegalStateException("No recommendations found for these shows yet.")
                    tally.values.sortedByDescending { it.votes }
                }
                LoadContent(state) { picks ->
                    CardGrid(picks, key = { it.ref.malId }) { p ->
                        CoverCard(
                            title = p.ref.titles().shown(),
                            imageUrl = p.ref.imageUrl,
                            onClick = { onOpenAnime(p.ref.malId) },
                            onLongClick = p.ref.titles().shown().let { t -> { animeMenu(MenuTarget(p.ref.malId, t)) } },
                            type = p.ref.type,
                            width = null,
                            badge = if (p.votes > 1) CardBadge("×${p.votes}", Kanbu.Primary) else null,
                            footer = "Like ${p.because}",
                        )
                    }
                }
            }
        }
    }

    if (picker) {
        AlertDialog(
            onDismissRequest = { picker = false },
            containerColor = Kanbu.Card,
            title = { Text("Recommend based on", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    RecSource.entries.forEach { s ->
                        Text(
                            s.label, color = if (s == source) Kanbu.Accent else Color.White, fontSize = 16.sp,
                            fontWeight = if (s == source) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.fillMaxWidth().clickable { source = s; picker = false }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = {},
        )
    }
}

@Composable
fun LocalSearchScreen(
    onBack: () -> Unit,
    onOpenAnime: (Int) -> Unit,
    onSettings: () -> Unit,
    startSearching: Boolean = false,
    onGlobalSearch: (String) -> Unit = {},
) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.LIBRARY, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val loggedIn by app.auth.loggedIn.collectAsState()
    var text by rememberSaveable { mutableStateOf("") }
    // The text as of the last Enter press, not the live field.
    var submitted by rememberSaveable { mutableStateOf("") }
    val keyboardFocus = LocalFocusManager.current
    var searching by rememberSaveable { mutableStateOf(startSearching) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(searching) { if (searching) runCatching { focus.requestFocus() } }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var minScore by rememberSaveable { mutableStateOf<Int?>(null) }
    var menu by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        if (searching) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (startSearching) onBack() else { searching = false; text = ""; submitted = "" } }, modifier = Modifier.size(52.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search", tint = Kanbu.Accent) }
                // Same search bar as the rest of the app; a hardware keyboard's Enter searches too.
                com.ricky.kanbu.ui.components.KanbuSearchField(
                    value = text, onValueChange = { text = it },
                    placeholder = "Search your list",
                    onSearch = { submitted = text.trim(); keyboardFocus.clearFocus() },
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    fieldModifier = Modifier.focusRequester(focus).onPreviewKeyEvent { e ->
                        if (e.key == Key.Enter || e.key == Key.NumPadEnter) {
                            if (e.type == KeyEventType.KeyUp) { submitted = text.trim(); keyboardFocus.clearFocus() }
                            true
                        } else false
                    },
                )
            }
        } else {
            KanbuTopBar("Local Anime Search", onBack = onBack) {
                IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, "Search", tint = Color.White, modifier = Modifier.size(28.dp)) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box {
                ChevronPill(genre ?: "Genre") { menu = "genre" }
                DropdownMenu(menu == "genre", { menu = null }, containerColor = Kanbu.Card, modifier = Modifier.width(348.dp)) {
                    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GenreCell("Any genre", genre == null, Modifier.fillMaxWidth()) { genre = null; menu = null }
                        GENRES.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { g -> GenreCell(g, genre == g, Modifier.weight(1f)) { genre = g; menu = null } }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            Box {
                ChevronPill(type ?: "Series Type") { menu = "type" }
                DropdownMenu(menu == "type", { menu = null }, containerColor = Kanbu.Card) {
                    DropdownMenuItem(text = { Text("Any type", color = Color.White) }, onClick = { type = null; menu = null })
                    library.mapNotNull { it.type }.distinct().sorted().forEach { t ->
                        DropdownMenuItem(text = { Text(t, color = Color.White) }, onClick = { type = t; menu = null })
                    }
                }
            }
            Box {
                ChevronPill(minScore?.let { "Score $it+" } ?: "Minimum Score") { menu = "score" }
                DropdownMenu(menu == "score", { menu = null }, containerColor = Kanbu.Card) {
                    DropdownMenuItem(text = { Text("Any score", color = Color.White) }, onClick = { minScore = null; menu = null })
                    (10 downTo 1).forEach { s -> DropdownMenuItem(text = { Text("$s or higher", color = Color.White) }, onClick = { minScore = s; menu = null }) }
                }
            }
        }

        if (library.isEmpty()) {
            EmptyState(
                "",
                "With a MyAnimeList account you can keep track of what you are watching, receive recommendations and more!",
                action = if (loggedIn) null else "Login",
                onAction = onSettings,
            )
            return@Column
        }
        // Your list doesn't store genres, so they're fetched once a genre filter is picked.
        val genreState = if (genre != null) rememberLoad("genres", library.size) { app.catalog.genresFor(library.map { it.animeId }) } else null
        if (genreState?.load is Load.Loading) {
            LoadingBox(); return@Column
        }
        val genres: Map<Int, List<String>>? = (genreState?.load as? Load.Ok)?.value
        val results = library.filter { e ->
            (submitted.isBlank() || e.titles().matches(submitted)) &&
                (type == null || e.type == type) &&
                (minScore == null || e.score >= (minScore ?: 0)) &&
                (genre == null || genres?.get(e.animeId)?.contains(genre) == true)
        }.sortedBy { it.title.lowercase() }
        Text(
            "${"%,d".format(results.size)} ${if (results.size == 1) "show" else "shows"} · ${"%,d".format(results.sumOf { it.watched })} episodes watched",
            color = Kanbu.TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 14.dp, top = 2.dp, bottom = 4.dp),
        )
        if (results.isEmpty()) {
            if (submitted.isNotBlank()) {
                EmptyState(
                    "Not on your list",
                    "None of your shows match \"$submitted\".",
                    action = "Search all anime for \"$submitted\"",
                    onAction = { onGlobalSearch(submitted) },
                )
            } else {
                EmptyState("", "None of your shows match these filters.")
            }
        } else {
            CardGrid(results, key = { it.animeId }) { e ->
                val s = ListStatus.of(e.status)
                CoverCard(
                    title = e.titles().shown(),
                    imageUrl = e.imageUrl,
                    onClick = { onOpenAnime(e.animeId) },
                    onLongClick = e.titles().shown().let { t -> { animeMenu(MenuTarget(e.animeId, t)) } },
                    width = null,
                    type = e.type,
                    bottomBadge = CardBadge(s.label, Kanbu.statusColor(s)),
                    score = e.score.takeIf { it > 0 }?.toString(),
                    footer = com.ricky.kanbu.ui.components.episodeFooter(e.watched, e.totalEpisodes),
                )
            }
        }
    }
}

@Composable
private fun ChevronPill(text: String, onClick: () -> Unit) {
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(50)).background(Kanbu.Accent).clickable(onClick = onClick).padding(start = 8.dp, end = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun GenreCell(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(4.dp))
            .border(if (selected) 2.dp else 1.dp, if (selected) Kanbu.Accent else Kanbu.TextDim.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
    }
}
