@file:OptIn(ExperimentalLayoutApi::class)

package com.ricky.kanbu.ui.screens

import androidx.compose.material.icons.automirrored.filled.Chat
import com.ricky.kanbu.ui.components.swipeTabs
import androidx.compose.animation.core.animateFloat
import androidx.compose.material3.CircularProgressIndicator
import com.ricky.kanbu.ui.components.MenuTarget
import com.ricky.kanbu.ui.components.AnimeMenuKind
import com.ricky.kanbu.ui.components.rememberAnimeMenu
import androidx.activity.compose.BackHandler
import com.ricky.kanbu.ui.components.ScoreBarChart
import com.ricky.kanbu.ui.components.ServicePickerDialog
import com.ricky.kanbu.ui.components.DEBRID_CHOICE_PREFIX
import com.ricky.kanbu.ui.components.openInAppBrowser
import com.ricky.kanbu.ui.components.CoverViewer
import com.ricky.kanbu.ui.components.launchCastApp
import com.ricky.kanbu.ui.components.isInstalled
import com.ricky.kanbu.ui.components.CastAppDialog
import com.ricky.kanbu.ui.components.CAST_APPS
import androidx.compose.material.icons.filled.Cast
import com.ricky.kanbu.ui.components.TitleInfoButton
import com.ricky.kanbu.ui.components.shown
import com.ricky.kanbu.data.titles
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.request.ImageRequest
import com.ricky.kanbu.MainActivity
import com.ricky.kanbu.R
import com.ricky.kanbu.data.alerts.EpisodeAlerts
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ExtraSites
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.CharacterRole
import com.ricky.kanbu.data.jikan.StreamLink
import com.ricky.kanbu.data.local.EpisodeNote
import com.ricky.kanbu.data.PendingEdits
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.ui.components.CardBadge
import com.ricky.kanbu.ui.components.CoverCard
import com.ricky.kanbu.ui.components.CoverRow
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTabs
import com.ricky.kanbu.ui.components.Load
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.LoadState
import com.ricky.kanbu.ui.components.LoadingBox
import com.ricky.kanbu.ui.components.OutlineAccentButton
import com.ricky.kanbu.ui.components.OptionItem
import com.ricky.kanbu.ui.components.OptionsSheet
import com.ricky.kanbu.ui.components.OutlineChip
import com.ricky.kanbu.ui.components.SectionCard
import com.ricky.kanbu.ui.components.formatScore
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

@Composable
fun DetailScreen(
    animeId: Int,
    onBack: () -> Unit,
    onOpenAnime: (Int) -> Unit,
    onSettings: () -> Unit,
    onOpenGenre: (String) -> Unit = {},
    onOpenStudio: (String) -> Unit = {},
    /** Plays a found episode; animeId and episode let the player mark it watched and resume it. */
    onPlay: (url: String, title: String, animeId: Int, episode: Int) -> Unit = { _, _, _, _ -> },
    onOpenRecs: (Int) -> Unit = {},
    /** Opens a character's page: Kanbu character ID, name, and this anime's ID. */
    onOpenCharacter: (id: Int, name: String, animeId: Int) -> Unit = { _, _, _ -> },
) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val state = rememberLoad(animeId) { app.catalog.anime(animeId) }

    when (val load = state.load) {
        is Load.Ok -> DetailContent(load.value, onBack, onOpenAnime, onSettings, onOpenGenre, onOpenStudio, onPlay, onOpenRecs, onOpenCharacter)
        else -> Column(Modifier.fillMaxSize()) {
            com.ricky.kanbu.ui.components.KanbuTopBar("", onBack = onBack)
            LoadContent(state, Modifier.fillMaxSize(), fullScreen = true) {}
        }
    }
}

private enum class DialogKind { STATUS, PROGRESS, SCORE, NOTE, SITES }

@Composable
private fun DetailContent(
    anime: Anime,
    onBack: () -> Unit,
    onOpenAnime: (Int) -> Unit,
    onSettings: () -> Unit,
    onOpenGenre: (String) -> Unit,
    onOpenStudio: (String) -> Unit,
    onPlay: (url: String, title: String, animeId: Int, episode: Int) -> Unit,
    onOpenRecs: (Int) -> Unit,
    onOpenCharacter: (id: Int, name: String, animeId: Int) -> Unit,
) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val saved by app.library.observe(anime.malId).collectAsState(initial = null)
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.BROWSE, onOpenAnime)
    // Status, episode, score and removal changes (from here or the player) wait until Update is tapped;
    // the page shows them as if saved.
    val pendingEdits by app.pendingEdits.edits.collectAsState()
    val pending = pendingEdits[anime.malId]
    val draft = pending?.entry
    val entry: LibraryEntry? = when {
        pending == null -> saved
        draft == null -> null
        else -> saved?.copy(status = draft.status, watched = draft.watched, score = draft.score) ?: draft
    }
    val unsaved = when {
        pending == null -> false
        draft == null -> saved != null
        else -> saved.let { s -> s == null || draft.status != s.status || draft.watched != s.watched || draft.score != s.score }
    }
    val setDraft = { e: LibraryEntry -> app.pendingEdits.set(anime.malId, PendingEdits.Edit(e)) }
    val clearDraft = { app.pendingEdits.set(anime.malId, null) }
    // Spinner on the Update button while saving; kept up at least briefly so the save is visible.
    var updating by remember { mutableStateOf(false) }
    val applyDraft: () -> Unit = {
        pending?.let { p ->
            if (!updating) scope.launch {
                updating = true
                val started = System.currentTimeMillis()
                runCatching {
                    val d = p.entry
                    if (d == null) { if (saved != null) app.library.remove(anime.malId) } else app.library.applyEdit(saved, d)
                    clearDraft()
                }
                kotlinx.coroutines.delay((600 - (System.currentTimeMillis() - started)).coerceAtLeast(0))
                updating = false
            }
        }
    }
    val debridServices by app.debrid.connected.collectAsState()
    var playEpisode by remember { mutableStateOf<Int?>(null) }
    val loggedIn by app.auth.loggedIn.collectAsState()
    // Notes and favourite characters live on Kanbu's sync server: none show while signed out.
    val notes = app.kanon.notesFor(anime.malId).collectAsState(initial = emptyList()).value.takeIf { loggedIn }.orEmpty()
    val favoriteIds = app.kanon.favoriteIds().collectAsState(initial = emptyList()).value.takeIf { loggedIn }.orEmpty()
    val characters = rememberLoad(anime.malId, "chars") { app.catalog.characters(anime.malId) }
    val recommendations = rememberLoad(anime.malId, "recs") { app.catalog.recommendations(anime.malId) }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    // Recommendations skip shows you've completed or are watching; planned ones still show.
    val completedIds = remember(library) {
        library.filter { it.status == ListStatus.COMPLETED.key || it.status == ListStatus.WATCHING.key }.map { it.animeId }.toSet()
    }
    val sameStudio = rememberLoad(anime.malId, "studio") {
        anime.studios.firstOrNull()?.let { st -> app.catalog.byStudio(st.name).filter { it.malId != anime.malId }.take(20) }.orEmpty()
    }
    var tab by rememberSaveable { mutableStateOf(0) }
    var dialog by remember { mutableStateOf<DialogKind?>(null) }
    var editingNote by remember { mutableStateOf<EpisodeNote?>(null) }
    // "debrid:TORBOX"-style values mean the Watch button plays through that debrid service.
    // This show's own choice wins over the one remembered for every show.
    var siteName by rememberSaveable(anime.malId) { mutableStateOf(app.settings.serviceFor(anime.malId) ?: app.settings.preferredService) }
    // The Sites tab is the default: its first site unless you picked or remembered another site or a debrid service.
    val extraSites = remember(anime.malId) { ExtraSites.forTitle(anime.title) }
    val allSites = anime.streaming + extraSites
    val pickedDebrid = siteName?.takeIf { it.startsWith(DEBRID_CHOICE_PREFIX) }?.removePrefix(DEBRID_CHOICE_PREFIX)
        ?.let { n -> debridServices.firstOrNull { it.name == n } }
    val pickedSite = if (pickedDebrid != null) null
        else allSites.firstOrNull { it.name == siteName } ?: extraSites.firstOrNull() ?: allSites.firstOrNull()
    var castDialog by remember { mutableStateOf(false) }
    var downloadsOpen by remember { mutableStateOf(false) }
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    val bookmarks by app.settings.bookmarks.collectAsState()
    val castUrl = pickedSite?.url
    // AnimePahe, AniStream, AnimeSuge, AniXo, JustAnime, Kuroko, AnimeX, AniPM and Yomi link straight to the show's next episode (or show page) when they find a match.
    val total = anime.episodes?.takeIf { it > 0 }
    val nextToWatch = ((entry?.watched ?: 0) + 1).let { n -> if (total != null) n.coerceAtMost(total) else n }
    val openSite: (StreamLink, Int) -> Unit = { site, episode ->
        // Episodes from sites play in Kanbu's own player, the same one debrid uses.
        if (site.name !in ExtraSites.resolved) openInAppBrowser(context, site.url, anime.malId, autoPlay = true)
        else scope.launch {
            // AnimePahe and AnimeSuge answer slowly: say something at once so the tap doesn't look ignored.
            if (site.name == ExtraSites.ANIMEPAHE || site.name == ExtraSites.ANIMESUGE) Toast.makeText(context, "Finding episode $episode on ${site.name}…", Toast.LENGTH_SHORT).show()
            val page = when (site.name) {
                ExtraSites.ANIMEPAHE -> app.animePahe.pageFor(anime, episode)
                ExtraSites.ANIMESUGE -> app.animeSuge.pageFor(anime, episode)
                ExtraSites.ANIXO -> app.aniXo.pageFor(anime, episode)
                ExtraSites.JUSTANIME -> app.justAnime.pageFor(anime, episode)
                ExtraSites.KUROKO -> app.kuroko.pageFor(anime, episode)
                ExtraSites.ANIMEX -> app.animeX.pageFor(anime, episode)
                ExtraSites.ANIPM -> app.aniPm.pageFor(anime, episode)
                ExtraSites.YOMI -> app.yomi.pageFor(anime, episode)
                else -> app.aniStream.pageFor(anime, episode)
            }
            openInAppBrowser(context, page ?: site.url, anime.malId, autoPlay = true)
        }
    }
    // The Watch choice, for the Watch button and the Episodes tab alike: debrid's source list or the site's episode page.
    val watch: (Int) -> Unit = { episode ->
        if (pickedDebrid != null) { app.episodes.service = pickedDebrid.name; playEpisode = episode }
        else pickedSite?.let { openSite(it, episode) }
    }
    /** The picker was opened from the Episodes tab: picking a site there only switches to it. */
    var switchOnly by remember { mutableStateOf(false) }

    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    val malUrl = "https://myanimelist.net/anime/${anime.malId}"
    val share = {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${anime.title} $malUrl")
        runCatching { context.startActivity(Intent.createChooser(send, "Share")) }
        Unit
    }
    val shownTitle = anime.titles().shown()
    var optionsOpen by remember { mutableStateOf(false) }
    var synonymsOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val toggleFavorite: (CharacterRole) -> Unit = { role ->
        val c = role.character
        if (!loggedIn) { toast("Sign in to MyAnimeList to save favourite characters"); onSettings() }
        else scope.launch {
            if (c.malId in favoriteIds) app.kanon.removeFavorite(c.malId)
            else app.kanon.addFavorite(c.malId, anime.malId, anime.title, c.name, c.imageUrl)
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Header(
            anime, onBack,
            onOptions = { optionsOpen = true },
            onShare = share,
            onDownloads = { downloadsOpen = true },
            onCast = {
                // A remembered casting app opens straight away; otherwise show the chooser.
                val remembered = CAST_APPS.firstOrNull { it.pkg == app.settings.castApp }
                if (remembered != null && isInstalled(context, remembered.pkg)) launchCastApp(context, remembered, castUrl)
                else castDialog = true
            },
        )
        val tabs = listOf("Main", "Episodes", if (loggedIn) "Notes (${notes.size})" else "Notes", "Characters", "Reviews", "Pictures", "Songs", "News", "Videos")
        KanbuTabs(tabs, tab, { tab = it })
        // Swipe sideways on the content to change tab.
        Column(Modifier.fillMaxSize().swipeTabs(tabs.size, tab) { tab = it }) {

            when (tab) {
                0 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 5.dp, bottom = 24.dp)) {
                    item {
                        val current = entry
                        StatusRow(
                            current,
                            bookmarked = bookmarks.any { it.malId == anime.malId },
                            onStatus = { dialog = DialogKind.STATUS },
                            onProgress = { dialog = if (current == null) DialogKind.STATUS else DialogKind.PROGRESS },
                            onScore = { dialog = if (current == null) DialogKind.STATUS else DialogKind.SCORE },
                            onBookmark = { app.settings.toggleBookmark(anime) },
                        )
                        if (current != null && anime.streaming.isEmpty() && debridServices.isEmpty()) {
                            PlusOneRow(current) { setDraft(app.library.withProgress(current, current.watched + 1)) }
                        }
                        if (pickedSite == null && pickedDebrid == null) {
                            UpdateButton(Modifier.padding(start = 7.dp, end = 7.dp, top = 8.dp), unsaved, updating, pending, applyDraft, signedIn = loggedIn)
                        }
                    }
                    if (!loggedIn) item {
                        Column(
                            Modifier.padding(horizontal = 7.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(4.dp))
                                .background(Kanbu.Warning).clickable(onClick = onSettings).padding(16.dp),
                        ) {
                            Text("Sign in with MyAnimeList", color = Kanbu.OnWarning, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Signed in, Kanbu keeps your list in sync with MyAnimeList, and your notes and favorite characters on all your devices.",
                                color = Kanbu.OnWarning, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp,
                            )
                        }
                    }
                    // Watch: a streaming site (opens its app if installed) or a debrid service (plays the next episode in Kanbu).
                    if (pickedSite != null || pickedDebrid != null) item {
                        SectionCard(
                            "Watch", horizontalMargin = 7.dp,
                            link = if (allSites.size + debridServices.size > 1) "Pick a different site" else null,
                            onLink = { switchOnly = false; dialog = DialogKind.SITES },
                        ) {
                            Row(Modifier.padding(horizontal = 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Button(
                                    onClick = { watch(nextToWatch) },
                                    modifier = Modifier.weight(1f).height(56.dp),
                                    shape = RoundedCornerShape(4.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Kanbu.Primary, contentColor = Color.White),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, tint = Color.Black)
                                    Text(
                                        if (pickedDebrid != null) "EP $nextToWatch · ${pickedDebrid.label.uppercase()}" else pickedSite!!.name.uppercase(),
                                        fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, fontSize = 15.sp,
                                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1,
                                    )
                                }
                                val current = entry
                                if (current != null) {
                                    Button(
                                        onClick = { haptics.confirm(); setDraft(app.library.withProgress(current, current.watched + 1)) },
                                        modifier = Modifier.width(88.dp).height(56.dp),
                                        shape = RoundedCornerShape(4.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Kanbu.Secondary, contentColor = Color.White),
                                    ) { Text("+1", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                                }
                            }
                            UpdateButton(Modifier.padding(start = 7.dp, end = 7.dp, top = 8.dp), unsaved, updating, pending, applyDraft, signedIn = loggedIn)
                        }
                    }
                    if (anime.genres.isNotEmpty()) item {
                        SectionCard("Genres", horizontalMargin = 7.dp) {
                            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                anime.genres.forEach { g -> OutlineChip(g.name, { onOpenGenre(g.name) }, small = true) }
                            }
                        }
                    }
                    anime.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
                        item {
                            var open by rememberSaveable { mutableStateOf(false) }
                            SectionCard("Synopsis", horizontalMargin = 7.dp, link = if (open) "Show less" else "Read more", onLink = { open = !open }) {
                                Text(
                                    synopsis, color = Kanbu.Text, fontSize = 15.sp, lineHeight = 22.sp,
                                    maxLines = if (open) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp).clickable { open = !open },
                                )
                            }
                        }
                    }
                    item {
                        SectionCard("More Info", horizontalMargin = 7.dp) {
                            Column(Modifier.padding(horizontal = 12.dp)) {
                                infoRows(anime).forEach { (k, v) ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Text(k, color = Kanbu.TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 16.dp))
                                        if (k == "Studio" || k == "Studios") {
                                            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                                                anime.studios.forEach { st ->
                                                    Text(st.name, color = Kanbu.Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                                        textDecoration = TextDecoration.Underline, modifier = Modifier.clickable { onOpenStudio(st.name) })
                                                }
                                            }
                                        } else {
                                            Text(v, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                                if (anime.scoreDistribution.any { it > 0 }) {
                                    Spacer(Modifier.height(16.dp))
                                    Text("Score Distribution", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    val votes = anime.scoreDistribution.sum()
                                    val yours = entry?.score?.takeIf { it > 0 }
                                    Text(
                                        "%,d AniList ratings".format(votes) + (yours?.let { " · yours: $it" } ?: ""),
                                        color = Kanbu.TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    ScoreBarChart(anime.scoreDistribution, height = 240.dp, highlight = yours)
                                }
                            }
                        }
                    }
                    item {
                        // Where to talk about the show; its details (type, episodes, length…) are in More Info.
                        SectionCard("Discussion", horizontalMargin = 7.dp) {
                            FlowRow(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PillButton("Reddit", Icons.Filled.Forum, Color(0xFFFF4500), logo = com.ricky.kanbu.data.siteLogo("reddit.com")) {
                                    open("https://www.reddit.com/r/anime/search/?q=${Uri.encode(anime.title)}&restrict_sr=1")
                                }
                                // Discord's server directory, searched for the show: its fan and watch-along servers.
                                PillButton("Discord", Icons.AutoMirrored.Filled.Chat, Color(0xFF5865F2), logo = com.ricky.kanbu.data.siteLogo("discord.com")) {
                                    open("https://discord.com/servers?query=${Uri.encode(anime.titleEnglish ?: anime.title)}")
                                }
                                PillButton("MAL", Icons.AutoMirrored.Filled.OpenInNew, Color(0xFF2E51A2), logo = com.ricky.kanbu.data.siteLogo("myanimelist.net")) { open(malUrl) }
                            }
                        }
                    }
                    item {
                        SectionCard("Characters", horizontalMargin = 7.dp, link = "View All", onLink = { tab = 3 }) {
                            CharacterContent(characters) { list ->
                                LazyRow(contentPadding = PaddingValues(horizontal = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(list.take(20), key = { it.character.malId }) { role ->
                                        CharacterTile(role, role.character.malId in favoriteIds, Modifier.width(110.dp), { onOpenCharacter(role.character.malId, role.character.name, anime.malId) }) { toggleFavorite(role) }
                                    }
                                }
                            }
                        }
                    }
                    if (anime.related.isNotEmpty()) item {
                        SectionCard("Related", horizontalMargin = 7.dp) {
                            CoverRow(anime.related.sortedBy { relationRank(it.relation) }, key = { it.entry.malId }) { r ->
                                CoverCard(r.entry.titles().shown(), r.entry.imageUrl, { onOpenAnime(r.entry.malId) }, badge = CardBadge(r.relation), type = r.entry.type,
                                    onLongClick = r.entry.titles().shown().let { t -> { animeMenu(MenuTarget(r.entry.malId, t)) } })
                            }
                        }
                    }
                    item {
                        val l = recommendations.load
                        val recs = (l as? Load.Ok)?.value?.filterNot { it.entry.malId in completedIds }?.take(15).orEmpty()
                        if (recs.isNotEmpty()) {
                            SectionCard("Recommendations", horizontalMargin = 7.dp, link = "View all", onLink = { onOpenRecs(anime.malId) }) {
                                CoverRow(recs, key = { it.entry.malId }) { rec ->
                                    CoverCard(rec.entry.titles().shown(), rec.entry.imageUrl, { onOpenAnime(rec.entry.malId) }, type = rec.entry.type,
                                        onLongClick = rec.entry.titles().shown().let { t -> { animeMenu(MenuTarget(rec.entry.malId, t)) } })
                                }
                            }
                        }
                    }
                    anime.studios.firstOrNull()?.let { studio ->
                        item {
                            val l = sameStudio.load
                            if (l is Load.Ok && l.value.isNotEmpty()) {
                                SectionCard("More from ${studio.name}", horizontalMargin = 7.dp, link = "View all", onLink = { onOpenStudio(studio.name) }) {
                                    CoverRow(l.value, key = { it.malId }) { a ->
                                        CoverCard(a.titles().shown(), a.imageUrl, { onOpenAnime(a.malId) }, type = a.type,
                                            onLongClick = a.titles().shown().let { t -> { animeMenu(MenuTarget(a.malId, t, a)) } })
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> EpisodesTab(
                    anime,
                    watched = entry?.watched ?: 0,
                    source = pickedDebrid?.label ?: pickedSite?.name,
                    sourceIcon = pickedDebrid?.let { com.ricky.kanbu.data.siteLogo(it.domain) } ?: pickedSite?.icon,
                    onPickSource = { switchOnly = true; dialog = DialogKind.SITES },
                    onWatch = { episode ->
                        // Paid sites only link to the show, not to one episode.
                        if (pickedDebrid == null && pickedSite != null && pickedSite.name !in ExtraSites.resolved) toast("Pick episode $episode on ${pickedSite.name}")
                        watch(episode)
                    },
                )

                2 -> if (!loggedIn) {
                    com.ricky.kanbu.ui.components.SignInToSync("Episode notes", onSettings)
                } else {
                    // A Summary card, then one card per episode; tap a card to write or edit its note.
                    val byEpisode = notes.associateBy { it.episode }
                    val known = anime.episodes?.takeIf { it > 0 }
                    val count = maxOf(known ?: ((entry?.watched ?: 0) + 1), notes.maxOfOrNull { it.episode } ?: 0, 1)
                    val edit = { episode: Int -> editingNote = byEpisode[episode] ?: EpisodeNote(anime.malId, anime.title, episode, "", createdAt = 0L); dialog = DialogKind.NOTE }
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item {
                            Text(
                                "Notes are private", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
                            )
                        }
                        items((0..count).toList(), key = { "note-$it" }) { ep ->
                            NoteCard(
                                title = if (ep == SUMMARY_EPISODE) "Summary" else "Episode $ep",
                                text = byEpisode[ep]?.text,
                                onEdit = { edit(ep) },
                                onDelete = { scope.launch { app.kanon.deleteNote(anime.malId, ep) } },
                            )
                        }
                    }
                }

                3 -> CharacterContent(characters) { list ->
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(110.dp),
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(list.size, key = { list[it].character.malId }) { i ->
                            val role = list[i]
                            CharacterTile(role, role.character.malId in favoriteIds, Modifier.fillMaxWidth(), { onOpenCharacter(role.character.malId, role.character.name, anime.malId) }) { toggleFavorite(role) }
                        }
                    }
                }
                4 -> ReviewsTab(anime.malId) { url -> openInAppBrowser(context, url) }
                5 -> PicturesTab(anime.malId, anime.title)
                6 -> SongsTab(anime.malId) { q -> openInAppBrowser(context, "https://www.youtube.com/results?search_query=" + Uri.encode(q)) }
                7 -> NewsTab(anime.malId) { url -> openInAppBrowser(context, url) }
                // YouTube videos play full screen in Kanbu (YouTube's own player); anything else opens outside the app.
                else -> VideosTab(anime.malId) { url ->
                    com.ricky.kanbu.ui.browser.YouTubeActivity.intent(context, url)?.let { context.startActivity(it) } ?: open(url)
                }
            }
        }
    }

    if (optionsOpen) {
        val current = saved
        val bookmarked = bookmarks.any { it.malId == anime.malId }
        OptionsSheet(
            listOfNotNull(
                current?.let { OptionItem(Icons.Filled.Delete, "Delete Anime") { confirmDelete = true } },
                OptionItem(Icons.Filled.Close, "Clear Saved URLs", gapAfter = true) {
                    app.settings.preferredService = null
                    app.settings.setServiceFor(anime.malId, null)
                    app.settings.castApp = null
                    siteName = null
                    toast("Saved services and casting app cleared")
                },
                OptionItem(Icons.Filled.Add, "Add Shortcut On Homescreen", accent = true) { scope.launch { pinShortcut(context, anime, shownTitle) } },
                OptionItem(if (bookmarked) Icons.Filled.Bookmarks else Icons.Outlined.Bookmarks, if (bookmarked) "Remove From Bookmarks" else "Add To Bookmarks") {
                    app.settings.toggleBookmark(anime)
                    toast(if (bookmarked) "Removed from Bookmarks" else "Added to Bookmarks")
                },
                OptionItem(Icons.Filled.ContentCopy, "Copy Title") { copyText(context, shownTitle) },
                current?.let {
                    OptionItem(Icons.Filled.Settings, "Sync Incorrect Episodes") {
                        scope.launch { app.library.fixEpisodes(it, anime.episodes) }
                        toast(if (anime.episodes != null) "Episode count set to ${anime.episodes} and synced" else "Synced with MyAnimeList")
                    }
                },
                OptionItem(Icons.Filled.Share, "Share Anime", onClick = share),
                OptionItem(Icons.Filled.TextFields, "Show Synonyms") { synonymsOpen = true },
                // Kanbu's own downloads for this show (the same as the Downloads button on the cover).
                OptionItem(Icons.Filled.Download, "Download Manager") { downloadsOpen = true },
                OptionItem(Icons.AutoMirrored.Filled.OpenInNew, "Open On MyAnimeList") { open(malUrl) },
                OptionItem(Icons.AutoMirrored.Filled.OpenInNew, "Open On AniList") {
                    scope.launch {
                        // AniList has its own IDs; a search for the title if this show's can't be found.
                        val id = app.aniStream.anilistId(anime.malId)
                        open(if (id != null) "https://anilist.co/anime/$id" else "https://anilist.co/search/anime?search=${Uri.encode(anime.title)}")
                    }
                },
                if (app.settings.castApp != null) OptionItem(Icons.Filled.Cast, "Change Casting App") { app.settings.castApp = null; castDialog = true } else null,
            ),
            onDismiss = { optionsOpen = false },
        )
    }
    }
    if (synonymsOpen) SynonymsDialog(anime) { synonymsOpen = false }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Kanbu.Card,
            title = { Text("Delete Anime?", color = Color.White) },
            text = { Text("This removes $shownTitle from your list" + (if (loggedIn) " on MyAnimeList too." else "."), color = Kanbu.Text) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; clearDraft(); scope.launch { app.library.remove(anime.malId) } }) { Text("Delete", color = Kanbu.Reddish) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Kanbu.TextDim) } },
        )
    }

    if (castDialog) {
        CastAppDialog(
            onPick = { castApp, rememberIt ->
                castDialog = false
                if (rememberIt) app.settings.castApp = castApp.pkg
                launchCastApp(context, castApp, castUrl)
            },
            onDismiss = { castDialog = false },
        )
    }

    when (dialog) {
        DialogKind.STATUS -> StatusDialog(
            current = entry?.let { ListStatus.of(it.status) },
            onPick = { status ->
                val e = entry
                // The list entry may not know the episode total; the show does, so Completed can fill every episode.
                setDraft(if (e == null) app.library.newEntry(anime, status) else app.library.withStatus(e.copy(totalEpisodes = e.totalEpisodes?.takeIf { it > 0 } ?: anime.episodes), status))
                dialog = null
            },
            onRemove = if (entry != null) ({ app.pendingEdits.set(anime.malId, PendingEdits.Edit(null)); dialog = null }) else null,
            onDismiss = { dialog = null },
        )
        DialogKind.PROGRESS -> entry?.let { e ->
            val total = e.totalEpisodes
            if (total != null && total > 0) {
                EpisodeGridDialog(e.watched, total, onSet = { v -> setDraft(app.library.withProgress(e, v)) }, onDismiss = { dialog = null })
            } else {
                ProgressDialog(e.watched, max = total, onSave = { v -> setDraft(app.library.withProgress(e, v)); dialog = null }, onDismiss = { dialog = null })
            }
        }
        DialogKind.SCORE -> entry?.let { e ->
            ScoreDialog(e.score, onPick = { v -> setDraft(app.library.withScore(e, v)); dialog = null }, onDismiss = { dialog = null })
        }
        DialogKind.NOTE -> editingNote?.let { note ->
            NoteDialog(
                note = note,
                onSave = { text ->
                    scope.launch { app.kanon.saveNote(anime.malId, anime.title, note.episode, text) }
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        DialogKind.SITES -> ServicePickerDialog(
            services = anime.streaming,
            extra = extraSites,
            current = pickedSite?.name,
            preferred = app.settings.preferredService,
            debrid = debridServices,
            pickedDebrid = pickedDebrid,
            onPickDebrid = { s, rememberAll ->
                siteName = DEBRID_CHOICE_PREFIX + s.name
                app.episodes.service = s.name
                // Always remembered for this show; for every show too when asked.
                app.settings.setServiceFor(anime.malId, DEBRID_CHOICE_PREFIX + s.name)
                if (rememberAll) app.settings.preferredService = DEBRID_CHOICE_PREFIX + s.name
                dialog = null
            },
            onConnectDebrid = { dialog = null; onSettings() },
            onPick = { s, rememberAll ->
                siteName = s.name
                app.settings.setServiceFor(anime.malId, s.name)
                if (rememberAll) app.settings.preferredService = s.name
                dialog = null
                if (!switchOnly) openSite(s, nextToWatch)
            },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
    if (downloadsOpen) {
        val total = anime.episodes?.takeIf { it > 0 }
        ShowDownloadsDialog(
            animeId = anime.malId,
            showTitle = shownTitle,
            nextEpisode = ((entry?.watched ?: 0) + 1).let { n -> if (total != null) n.coerceAtMost(total) else n },
            hasDebrid = debridServices.isNotEmpty(),
            // The debrid source list for that episode; its download icon queues it.
            onDownloadEpisode = { ep -> downloadsOpen = false; playEpisode = ep },
            onConnectDebrid = { downloadsOpen = false; onSettings() },
            onPlay = { path, title, ep ->
                downloadsOpen = false
                onPlay(Uri.fromFile(java.io.File(path)).toString(), title, anime.malId, ep)
            },
            onDismiss = { downloadsOpen = false },
        )
    }

    playEpisode?.let { ep ->
        PlayEpisodeDialog(
            malId = anime.malId,
            showTitle = shownTitle,
            startEpisode = ep,
            totalEpisodes = anime.episodes?.takeIf { it > 0 },
            onPlay = { url, title, ep -> playEpisode = null; onPlay(url, title, anime.malId, ep) },
            onSettings = { playEpisode = null; onSettings() },
            onDismiss = { playEpisode = null },
        )
    }
}

private fun infoRows(anime: Anime): List<Pair<String, String>> = listOfNotNull(
    "Romaji" to anime.title,
    anime.titleEnglish?.let { "English" to it },
    anime.titleNative?.let { "Japanese" to it },
    anime.type?.let { "Type" to it },
    anime.episodes?.let { "Episodes" to it.toString() },
    anime.duration?.takeIf { it.isNotBlank() && !it.startsWith("Unknown") }?.let { "Ep. Duration" to it.replace(" per ep", "").replace(".", "") },
    anime.status?.let { "Status" to it },
    anime.season?.let { "Season" to "${it.replaceFirstChar { c -> c.uppercase() }} ${anime.year ?: ""}".trim() },
    anime.studios.takeIf { it.isNotEmpty() }?.let { (if (it.size == 1) "Studio" else "Studios") to it.joinToString(", ") { s -> s.name } },
    formatScore(anime.score)?.let { "Score" to it },
    anime.rank?.let { "Rank" to "#$it" },
    anime.members?.let { "Members" to "%,d".format(it) },
    anime.rating?.let { "Rating" to it },
    anime.broadcast?.string?.let { "Airing" to it },
    anime.genres.takeIf { it.isNotEmpty() }?.let { g -> "Genres" to g.joinToString(", ") { it.name } },
)

@Composable
private fun Header(
    anime: Anime,
    onBack: () -> Unit,
    onOptions: () -> Unit,
    onShare: () -> Unit,
    onCast: () -> Unit,
    onDownloads: () -> Unit,
) {
    var viewImage by remember { mutableStateOf<String?>(null) }
    val banner = anime.bannerUrl ?: anime.imageUrl
    val bannerHeight = 200.dp
    val overhang = 28.dp
    Box(Modifier.fillMaxWidth().height(bannerHeight + overhang)) {
        Box(Modifier.fillMaxWidth().height(bannerHeight).background(Kanbu.CardRaised)) {
            AsyncImage(banner, "Background image", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clickable { viewImage = banner })
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x99000000), 0.35f to Color(0x33000000), 1f to Color(0x55000000))))
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Spacer(Modifier.width(12.dp))
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(anime.titles().shown(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    TitleInfoButton(anime.titles(), size = 22.dp)
                }
                Text(
                    "OPTIONS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    modifier = Modifier.clickable(onClick = onOptions).padding(start = 8.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
                )
            }
        }
        AsyncImage(
            anime.imageUrl, anime.title, contentScale = ContentScale.Crop,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 15.dp).size(100.dp, 135.dp)
                .clip(RoundedCornerShape(2.dp)).background(Kanbu.Card)
                .clickable { viewImage = anime.imageUrl },
        )
        // overhang - 22dp centres the 44dp buttons on the banner's bottom edge.
        Row(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = overhang - 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundButton(Icons.Filled.Download, "Downloads", onDownloads)
            RoundButton(Icons.Filled.Share, "Share", onShare)
            RoundButton(Icons.Filled.Cast, "Cast", onCast)
        }
    }
    viewImage?.let { url -> CoverViewer(url, anime.titles().shown(), onDismiss = { viewImage = null }) }
}

@Composable
private fun SynonymsDialog(anime: Anime, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val names = (anime.titles().all().map { it.second } + anime.synonyms).distinct()
    AnYmeDialog("Synonyms", onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            names.forEach { n ->
                Text(
                    n, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.CardRaised)
                        .clickable { copyText(context, n); onDismiss() }.padding(12.dp),
                )
            }
            Text("Tap a title to copy it", color = Kanbu.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        }
    }
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Title", text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

private suspend fun pinShortcut(context: Context, anime: Anime, label: String) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        Toast.makeText(context, "Your launcher doesn't support shortcuts", Toast.LENGTH_SHORT).show()
        return
    }
    val bitmap = runCatching {
        val result = ImageLoader(context).execute(ImageRequest.Builder(context).data(anime.imageUrl).allowHardware(false).size(256).build())
        val b = result.drawable?.toBitmap() ?: return@runCatching null
        val side = minOf(b.width, b.height)
        Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 4, side, side)
    }.getOrNull()
    val icon = bitmap?.let { IconCompat.createWithBitmap(it) } ?: IconCompat.createWithResource(context, R.mipmap.ic_launcher)
    val intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
        .putExtra(EpisodeAlerts.EXTRA_ANIME_ID, anime.malId)
    val shortcut = ShortcutInfoCompat.Builder(context, "anime_${anime.malId}")
        .setShortLabel(label.take(24)).setLongLabel(label.take(60))
        .setIcon(icon).setIntent(intent).build()
    ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
}

/** Sequels and prequels first, then the main story and side stories; alternatives, characters and the rest last. Stable sort keeps source order within a rank. */
private fun relationRank(relation: String): Int {
    val r = relation.lowercase()
    return when {
        r.startsWith("sequel") -> 0
        r.startsWith("prequel") -> 1
        r.startsWith("parent") || r.startsWith("full story") -> 2
        r.startsWith("side story") -> 3
        r.startsWith("spin") -> 4
        r.startsWith("summary") || r.startsWith("compilation") -> 5
        r.startsWith("alternative") -> 6
        r.startsWith("character") -> 8
        else -> 7
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Kanbu.Accent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = Color(0xFF111A29), modifier = Modifier.size(22.dp)) }
}

@Composable
/** [logo] (the site's own icon) shows in place of [icon] once it loads. */
private fun PillButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, iconColor: Color, logo: String? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.75f)),
        contentPadding = PaddingValues(start = 6.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        modifier = Modifier.height(38.dp),
    ) {
        if (logo != null) {
            AsyncImage(logo, null, modifier = Modifier.size(24.dp).clip(RoundedCornerShape(5.dp)))
        } else {
            Box(Modifier.size(26.dp).clip(CircleShape).background(iconColor), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun CharacterContent(state: LoadState<List<CharacterRole>>, content: @Composable (List<CharacterRole>) -> Unit) {
    when (val l = state.load) {
        Load.Loading -> LoadingBox()
        is Load.Err -> Text(l.message, color = Kanbu.TextDim, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        is Load.Ok -> if (l.value.isEmpty()) {
            Text("No characters listed yet.", color = Kanbu.TextDim, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        } else content(l.value)
    }
}

@Composable
private fun CharacterTile(role: CharacterRole, favorite: Boolean, modifier: Modifier, onOpen: () -> Unit, onToggle: () -> Unit) {
    val c = role.character
    Column(modifier.clip(RoundedCornerShape(2.dp)).clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(110f / 170f).clip(RoundedCornerShape(2.dp)).background(Kanbu.CardRaised)) {
            AsyncImage(c.imageUrl, c.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxWidth().height(50.dp).background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))))
            IconButton(onClick = onToggle, modifier = Modifier.align(Alignment.TopEnd).size(40.dp)) {
                Icon(
                    if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                    tint = if (favorite) Kanbu.Heart else Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Text(
            c.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, minLines = 2,
            lineHeight = 18.sp, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp),
        )
    }
}

@Composable
private fun StatusRow(
    entry: LibraryEntry?,
    bookmarked: Boolean,
    onStatus: () -> Unit,
    onProgress: () -> Unit,
    onScore: () -> Unit,
    onBookmark: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        if (entry == null) StatusCell(Icons.Filled.Add, "Add", Kanbu.Accent, onStatus, Modifier.weight(1f))
        else StatusCell(Icons.Filled.Movie, ListStatus.of(entry.status).label, Color.White, onStatus, Modifier.weight(1f))
        StatusCell(Icons.Filled.Visibility, entry?.let { "${it.watched}/${it.totalEpisodes?.takeIf { t -> t > 0 } ?: "?"}" } ?: "–", Color.White, onProgress, Modifier.weight(1f))
        StatusCell(Icons.Filled.ThumbUp, (entry?.score ?: 0).toString(), Color.White, onScore, Modifier.weight(1f))
        StatusCell(
            if (bookmarked) Icons.Filled.Bookmarks else Icons.Outlined.Bookmarks,
            if (bookmarked) "Bookmarked" else "Bookmark", if (bookmarked) Kanbu.Accent else Color.White, onBookmark, Modifier.weight(1f),
        )
    }
}

/**
 * Saves the waiting status/episode/score changes. Always shown, the Watch button's height. With changes waiting, its
 * outline and label pulse blue in a loop until it's pressed (no fill); while saving it spins.
 */
@Composable
private fun UpdateButton(modifier: Modifier, hasChanges: Boolean, updating: Boolean, changeKey: Any?, onClick: () -> Unit, signedIn: Boolean = true) {
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "update-pulse")
    val glow by pulse.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(650), androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "glow",
    )
    // Update saves to MyAnimeList, so it stays greyed out until you sign in.
    val waiting = signedIn && hasChanges && !updating
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    val accent = when {
        !signedIn -> Kanbu.TextDim.copy(alpha = 0.3f)
        waiting -> Kanbu.Accent.copy(alpha = glow)
        updating -> Kanbu.Accent
        else -> Kanbu.Accent.copy(alpha = 0.25f)
    }
    OutlinedButton(
        onClick = { haptics.confirm(); onClick() },
        enabled = waiting,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(2.dp, accent),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Kanbu.Card, contentColor = androidx.compose.ui.graphics.lerp(Kanbu.Text, Color.White, glow),
            disabledContainerColor = Kanbu.Card, disabledContentColor = if (updating) Color.White else Kanbu.TextDim,
        ),
    ) {
        if (updating) {
            CircularProgressIndicator(color = Kanbu.Accent, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text("UPDATING", fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 2.sp)
        } else {
            Text("UPDATE", fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 2.sp)
        }
    }
}

@Composable
private fun PlusOneRow(entry: LibraryEntry, onPlusOne: () -> Unit) {
    val total = entry.totalEpisodes
    if (total != null && entry.watched >= total) return
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    Button(
        onClick = { haptics.confirm(); onPlusOne() },
        modifier = Modifier.padding(start = 7.dp, end = 7.dp, top = 8.dp).fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Kanbu.Secondary, contentColor = Color.White),
    ) { Text("+1  (episode ${entry.watched + 1})", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
private fun StatusCell(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, color: Color, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

@Composable
private fun AnYmeDialog(title: String, onDismiss: () -> Unit, sideMargin: androidx.compose.ui.unit.Dp = 12.dp, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = sideMargin).fillMaxWidth().clip(RoundedCornerShape(2.dp))
                .background(Kanbu.Card).padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
            content()
        }
    }
}

@Composable
private fun DialogTile(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 50.dp, color: Color = if (selected) Kanbu.Primary else Kanbu.CardRaised) {
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    Box(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(4.dp))
            .background(color).clickable { haptics.tick(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 24.sp)
    }
}

@Composable
private fun StatusDialog(current: ListStatus?, onPick: (ListStatus) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
    AnYmeDialog("Set your Status", onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(ListStatus.WATCHING, ListStatus.PLANNED, ListStatus.ON_HOLD, ListStatus.COMPLETED, ListStatus.DROPPED).forEach { s ->
                DialogTile(if (s == ListStatus.ON_HOLD) "On Hold" else s.label, s == current, { onPick(s) })
            }
            if (onRemove != null) DialogTile("Remove from list", selected = false, onClick = onRemove, color = Kanbu.Reddish)
        }
    }
}

@Composable
private fun ProgressDialog(initial: Int, max: Int?, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    val value = text.toIntOrNull()
    val known = max != null && max > 0
    val valid = value != null && value >= 0 && (!known || value <= max!!)
    AnYmeDialog("Set your Progress", onDismiss, sideMargin = 52.dp) {
        Text(
            if (known) "How many of the $max episodes have you watched?"
            else "Since it is unknown how many episodes this Anime has according to MyAnimeList, you have to manually enter how many episodes you have watched.",
            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp,
        )
        TextField(
            value = text,
            onValueChange = { text = it.filter(Char::isDigit).take(5) },
            singleLine = true,
            isError = !valid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, color = Color.White),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, errorContainerColor = Color.Transparent,
                focusedIndicatorColor = Kanbu.Accent, unfocusedIndicatorColor = Kanbu.TextDim, cursorColor = Kanbu.Accent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { if (valid) onSave(value!!) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Kanbu.Primary, contentColor = Color.White),
        ) { Text("SET", fontSize = 17.sp, letterSpacing = 1.sp) }
    }
}

/** Tapping a box sets progress to that episode; tapping the last watched one steps back by one. */
@Composable
private fun EpisodeGridDialog(watched: Int, total: Int, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf(watched.coerceIn(0, total)) }
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = (current - 10).coerceAtLeast(0))
    AnYmeDialog("Set your Progress", onDismiss) {
        Text(
            "$current of $total episodes watched", color = Kanbu.TextDim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            state = gridState,
            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            gridItems((1..total).toList()) { n ->
                val filled = n <= current
                Box(
                    Modifier.height(48.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (filled) Kanbu.Primary else Kanbu.CardRaised)
                        .clickable {
                            current = if (n == current) n - 1 else n
                            onSet(current)
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(n.toString(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { current = 0; onSet(0) },
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(4.dp),
            ) { Text("CLEAR", color = Color.White, fontSize = 16.sp, letterSpacing = 1.sp) }
            Button(
                onClick = onDismiss,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Kanbu.Primary, contentColor = Color.White),
            ) { Text("DONE", fontSize = 16.sp, letterSpacing = 1.sp) }
        }
    }
}

/** MyAnimeList's names for each score. */
private val SCORE_LABELS = listOf("Unrated", "Appalling", "Horrible", "Very Bad", "Bad", "Average", "Fine", "Good", "Very Good", "Great", "Masterpiece")

@Composable
private fun ScoreDialog(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AnYmeDialog("Rate this Anime", onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0..10).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { s -> DialogTile("$s\n${SCORE_LABELS[s]}", s == current, { onPick(s) }, Modifier.weight(1f), height = 58.dp) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Notes under episode 0 are the show's summary. */
private const val SUMMARY_EPISODE = 0

@Composable
private fun NoteCard(title: String, text: String?, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Kanbu.Card).clickable(onClick = onEdit)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            if (text != null) Text(text, color = Kanbu.Text, fontSize = 15.sp, lineHeight = 21.sp)
            else Text("Tap to add a note", color = Kanbu.TextDim, fontSize = 15.sp)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Note options", tint = Kanbu.TextDim) }
            DropdownMenu(menu, { menu = false }, containerColor = Kanbu.CardRaised) {
                DropdownMenuItem(
                    text = { Text(if (text == null) "Add note" else "Edit note", color = Color.White) },
                    onClick = { menu = false; onEdit() },
                )
                if (text != null) DropdownMenuItem(
                    text = { Text("Delete note", color = Color.White) },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun NoteDialog(note: EpisodeNote, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(note.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kanbu.Card,
        title = { Text(if (note.episode == SUMMARY_EPISODE) "Summary" else "Episode ${note.episode}", color = Color.White) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(512) },
                label = { Text("Note") },
                supportingText = { Text("${text.length}/512") },
                minLines = 3,
            )
        },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onSave(text.trim()) }) { Text("Save", color = Kanbu.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Kanbu.TextDim) } },
    )
}
