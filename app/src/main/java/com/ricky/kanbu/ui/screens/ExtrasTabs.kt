package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.async
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import kotlinx.coroutines.coroutineScope
import com.ricky.kanbu.data.Review
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.EpisodeInfo
import com.ricky.kanbu.data.NewsItem
import com.ricky.kanbu.data.Song
import com.ricky.kanbu.data.VideoItem
import com.ricky.kanbu.data.episodeProgress
import com.ricky.kanbu.data.isUpcoming
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu

private val listPadding = PaddingValues(start = 7.dp, end = 7.dp, top = 8.dp, bottom = 24.dp)

@Composable
private fun GroupTitle(text: String) {
    Text(text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 5.dp, top = 10.dp, bottom = 6.dp))
}

/**
 * Every episode in order: thumbnail on the left, its name with the description below it beside. The first [watched] are
 * marked. Tapping a thumbnail plays that episode through [source] (the Watch choice: a debrid service or a site).
 */
@Composable
fun EpisodesTab(anime: Anime, watched: Int, source: String?, sourceIcon: String?, onPickSource: () -> Unit, onWatch: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val state = rememberLoad(anime.malId, "episodes") { app.catalog.episodes(anime) }
    val positions = remember { context.getSharedPreferences(PLAYER_PREFS, android.content.Context.MODE_PRIVATE) }
    // Goes up when the player saves a position, so the bars are right on coming back from it.
    var saves by remember { mutableIntStateOf(0) }
    DisposableEffect(positions) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> saves++ }
        positions.registerOnSharedPreferenceChangeListener(listener)
        onDispose { positions.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    LoadContent(state, Modifier.fillMaxSize()) { episodes ->
        if (episodes.isEmpty()) {
            EmptyState("No episodes yet", "No episodes have been listed for this show yet.")
            return@LoadContent
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (source != null) item(key = "source") { SourcePicker(source, sourceIcon, onPickSource) }
            items(episodes, key = { it.number }) { ep ->
                val upcoming = ep.isUpcoming(anime.nextEpisode, anime.nextAiringAt, System.currentTimeMillis() / 1000, java.time.LocalDate.now())
                val seen = ep.number <= watched
                val progress = remember(saves, seen, ep) {
                    val length = positions.getLong(lengthKey(anime.malId, ep.number), 0L).takeIf { it > 0 } ?: ((ep.minutes ?: 0) * 60_000L)
                    episodeProgress(positions.getLong(resumeKey(anime.malId, ep.number, ""), 0L), length, seen)
                }
                EpisodeCard(ep, seen, progress, anime.bannerUrl ?: anime.imageUrl, onWatch = if (source != null && !upcoming) ({ onWatch(ep.number) }) else null)
            }
        }
    }
}

/** What episodes play through; tap to change it. */
@Composable
private fun SourcePicker(source: String, icon: String?, onClick: () -> Unit) {
    Row(
        Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick)
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Watch on", color = Kanbu.TextDim, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(8.dp))
        if (icon != null) {
            AsyncImage(icon, null, modifier = Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(6.dp))
        }
        Text(source, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Icon(Icons.Filled.ArrowDropDown, "Pick a site or debrid service", tint = Color.White)
    }
}

@Composable
private fun ThumbnailLabel(text: String, modifier: Modifier, color: Color = Color(0xB0000000)) {
    Text(
        text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp,
        modifier = modifier.padding(4.dp).clip(RoundedCornerShape(3.dp)).background(color).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/**
 * Tap the thumbnail to play ([onWatch] is null when it can't: not out yet) and the text to read all of a long
 * description. [progress] is how much has been played. Without a still, the show's own art stands in.
 */
@Composable
private fun EpisodeCard(episode: EpisodeInfo, watched: Boolean, progress: Float?, fallbackImage: String?, onWatch: (() -> Unit)?) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val description = episode.description ?: remember(episode.airDate) {
        val airs = episode.airDate?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
        if (airs != null && airs.isAfter(java.time.LocalDate.now())) "Airs " + airs.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
        else "No description yet."
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable { expanded = !expanded }.padding(10.dp)) {
        Box(
            Modifier.width(140.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp)).background(Color.Black)
                .then(if (onWatch != null) Modifier.clickable(onClickLabel = "Watch episode ${episode.number}", onClick = onWatch) else Modifier),
        ) {
            AsyncImage(episode.image ?: fallbackImage, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (onWatch != null) Box(Modifier.align(Alignment.Center)) { PlayBadge(30) }
            if (watched) ThumbnailLabel("Watched", Modifier.align(Alignment.TopStart), Kanbu.Primary)
            // A named episode still shows its number. The labels sit just above the progress bar.
            if (episode.title != null) ThumbnailLabel("EP ${episode.number}", Modifier.align(Alignment.BottomStart).padding(bottom = 2.dp))
            episode.minutes?.let { ThumbnailLabel("$it min", Modifier.align(Alignment.BottomEnd).padding(bottom = 2.dp)) }
            if (progress != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x99000000))) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Kanbu.Accent))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                episode.title ?: "Episode ${episode.number}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                description, color = if (episode.description != null) Kanbu.Text else Kanbu.TextDim, fontSize = 13.sp, lineHeight = 18.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SongsTab(malId: Int, onSearch: (String) -> Unit) {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val state = rememberLoad(malId, "songs") { app.catalog.songs(malId) }
    LoadContent(state, Modifier.fillMaxSize()) { songs ->
        if (songs.isEmpty()) {
            EmptyState("No songs listed", "MyAnimeList doesn't list any opening or ending themes for this show.")
            return@LoadContent
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Openings" to songs.filter { it.opening }, "Endings" to songs.filterNot { it.opening }).forEach { (title, group) ->
                if (group.isNotEmpty()) {
                    item(key = title) { GroupTitle(title) }
                    items(group, key = { (if (it.opening) "op" else "ed") + it.text }) { song -> SongRow(song) { onSearch(song.cleanText) } }
                }
            }
        }
    }
}

@Composable
private fun SongRow(song: Song, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Kanbu.Primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.cleanText, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            song.episodes?.let { Text(it, color = Kanbu.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
        }
        Icon(Icons.Filled.PlayArrow, "Search on YouTube", tint = Kanbu.Accent, modifier = Modifier.size(26.dp))
    }
}

@Composable
fun NewsTab(malId: Int, onOpen: (String) -> Unit) {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val state = rememberLoad(malId, "news") { app.catalog.news(malId) }
    LoadContent(state, Modifier.fillMaxSize()) { news ->
        if (news.isEmpty()) {
            EmptyState("No news yet", "MyAnimeList has no news articles about this show.")
            return@LoadContent
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(news, key = { it.url }) { item -> NewsCard(item) { onOpen(item.url) } }
        }
    }
}

@Composable
private fun NewsCard(item: NewsItem, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick).padding(10.dp)) {
        if (item.image != null) {
            AsyncImage(item.image, null, contentScale = ContentScale.Crop, modifier = Modifier.width(70.dp).height(104.dp).clip(RoundedCornerShape(4.dp)))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (item.date.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(item.date, color = Kanbu.TextDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun VideosTab(malId: Int, onOpen: (String) -> Unit) {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val state = rememberLoad(malId, "videos") { app.catalog.videos(malId) }
    LoadContent(state, Modifier.fillMaxSize()) { videos ->
        if (videos.isEmpty()) {
            EmptyState("No videos", "There are no trailers or theme song videos on YouTube for this show.")
            return@LoadContent
        }
        // One list, like MAL's video page: thumbnail on the left, title and link beside it.
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(videos, key = { it.kind + it.url }) { v -> VideoRow(v) { onOpen(v.url) } }
        }
    }
}

@Composable
private fun PlayBadge(size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color(0xB0000000)), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size((size * 0.6).dp))
    }
}

@Composable
private fun TrailerCard(video: VideoItem, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            AsyncImage(video.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            PlayBadge(56)
        }
        Text("${video.title} · ${video.site}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(12.dp))
    }
}

/** A video: 16:9 thumbnail (a music note for searches), then the title and the link. */
@Composable
private fun VideoRow(video: VideoItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(2.dp)).background(Kanbu.Card).clickable(onClick = onClick),
    ) {
        Box(Modifier.width(170.dp).fillMaxHeight().background(Color.Black), contentAlignment = Alignment.Center) {
            if (video.thumbnail != null) AsyncImage(video.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Filled.MusicNote, null, tint = Kanbu.Accent, modifier = Modifier.size(34.dp))
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(video.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
            Text(video.url.removePrefix("https://").removePrefix("www."), color = Kanbu.Text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
        }
    }
}

/** A YouTube search (theme song with no music video, or the soundtrack). */
@Composable
private fun SearchRow(video: VideoItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Kanbu.Primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.site, color = Kanbu.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Icon(Icons.Filled.PlayArrow, "Search on YouTube", tint = Kanbu.Accent, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun EpisodeRow(video: VideoItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            AsyncImage(video.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            PlayBadge(30)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (video.site.isNotBlank()) Text(video.site, color = Kanbu.Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** Both sites' reviews; a list is null when that site couldn't be reached (its error is kept to explain why). */
private class ReviewSet(val mal: List<Review>?, val aniList: List<Review>?, val malError: String?, val aniListError: String?)

private enum class ReviewFilter(val label: String, val domain: String) { ANILIST("AniList", "anilist.co"), MAL("MyAnimeList", "myanimelist.net") }

/** Reviews from one site at a time (AniList first, MyAnimeList from the dropdown), newest first. Tap a review to read all of it. */
@Composable
fun ReviewsTab(malId: Int, onOpen: (String) -> Unit) {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val state = rememberLoad(malId, "reviews") {
        coroutineScope {
            val mal = async { runCatching { app.catalog.malReviews(malId) } }
            val al = async { runCatching { app.catalog.aniListReviews(malId) } }
            val m = mal.await(); val a = al.await()
            if (m.isFailure && a.isFailure) throw (m.exceptionOrNull() ?: Exception("Couldn't load reviews"))
            ReviewSet(m.getOrNull(), a.getOrNull(), m.exceptionOrNull()?.message, a.exceptionOrNull()?.message)
        }
    }
    var filter by rememberSaveable { mutableStateOf(ReviewFilter.ANILIST) }
    var menuOpen by remember { mutableStateOf(false) }
    LoadContent(state, Modifier.fillMaxSize()) { set ->
        fun of(f: ReviewFilter) = if (f == ReviewFilter.MAL) set.mal.orEmpty() else set.aniList.orEmpty()
        val shown = of(filter).sortedByDescending { it.date }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "filter") {
                Box(Modifier.padding(vertical = 4.dp)) {
                    Row(
                        Modifier.clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable { menuOpen = true }
                            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(com.ricky.kanbu.data.siteLogo(filter.domain), null, modifier = Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)))
                        Spacer(Modifier.width(8.dp))
                        Text("${filter.label} (${of(filter).size})", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Filled.ArrowDropDown, "Pick a site", tint = Color.White)
                    }
                    androidx.compose.material3.DropdownMenu(menuOpen, { menuOpen = false }, containerColor = Kanbu.CardRaised) {
                        ReviewFilter.entries.forEach { f ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("${f.label} (${of(f).size})", color = if (f == filter) Kanbu.Accent else Color.White, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { AsyncImage(com.ricky.kanbu.data.siteLogo(f.domain), null, modifier = Modifier.size(16.dp).clip(RoundedCornerShape(3.dp))) },
                                onClick = { filter = f; menuOpen = false },
                            )
                        }
                    }
                }
            }
            // Say when one site couldn't be reached, so its missing reviews aren't mistaken for none.
            val failed = if (filter == ReviewFilter.MAL) set.malError else set.aniListError
            if (failed != null) item(key = "failed") {
                Text("Couldn't load reviews from ${filter.label}.", color = Kanbu.Reddish, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            if (shown.isEmpty()) item(key = "empty") {
                EmptyState("No reviews yet", "Nobody has reviewed this show on ${filter.label} yet.", Modifier.height(260.dp))
            }
            items(shown, key = { it.source + it.url + it.author }) { r -> ReviewCard(r) { if (r.url.isNotBlank()) onOpen(r.url) } }
        }
    }
}

@Composable
private fun ReviewCard(review: Review, onOpenSite: () -> Unit) {
    var expanded by rememberSaveable(review.url) { mutableStateOf(false) }
    var spoilerShown by rememberSaveable(review.url + "s") { mutableStateOf(false) }
    val mal = review.source == Review.MAL
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card)
            .clickable { if (review.spoiler && !spoilerShown) spoilerShown = true else expanded = !expanded }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (review.avatar != null) AsyncImage(review.avatar, null, contentScale = ContentScale.Crop, modifier = Modifier.size(36.dp).clip(CircleShape))
            else Box(Modifier.size(36.dp).clip(CircleShape).background(Kanbu.Primary))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(review.author, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val date = review.date.takeIf { it > 0 }?.let {
                    java.time.Instant.ofEpochSecond(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
                }
                val helpful = review.helpful.takeIf { it > 0 }?.let { if (mal) "$it reactions" else "$it liked it" }
                Text(listOfNotNull(date, helpful).joinToString(" · "), color = Kanbu.TextDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            review.score?.let {
                // The reviewer's score: large, no box behind it.
                Text("$it/10", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (mal) "MyAnimeList" else "AniList", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(if (mal) Color(0xFF2E51A2) else Color(0xFF02A9FF)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            review.tags.filterNot { it.isBlank() }.take(2).forEach { tag ->
                Spacer(Modifier.width(6.dp))
                Text(tag, color = Kanbu.TextDim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            if (review.spoiler) {
                Spacer(Modifier.width(6.dp))
                Text("Spoilers", color = Kanbu.Reddish, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (review.summary.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(review.summary, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
        }
        Spacer(Modifier.height(6.dp))
        if (review.spoiler && !spoilerShown) {
            Text("This review has spoilers. Tap to show it.", color = Kanbu.TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        } else {
            Text(
                review.body, color = Kanbu.Text, fontSize = 14.sp, lineHeight = 20.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 6, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row {
                Text(if (expanded) "Show less" else "Read more", color = Kanbu.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { expanded = !expanded })
                Spacer(Modifier.weight(1f))
                if (review.url.isNotBlank()) Text("Open on ${if (mal) "MAL" else "AniList"}", color = Kanbu.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onOpenSite))
            }
        }
    }
}

/** Posters and key art from MyAnimeList, then episode stills from AniList; tap one to see it full screen. */
@Composable
fun PicturesTab(malId: Int, title: String) {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val state = rememberLoad(malId, "pictures") {
        coroutineScope {
            val art = async { runCatching { app.catalog.pictures(malId) } }
            val stills = async { runCatching { app.catalog.stills(malId) } }
            val a = art.await(); val s = stills.await()
            if (a.isFailure && s.isFailure) throw (a.exceptionOrNull() ?: Exception("Couldn't load pictures"))
            a.getOrDefault(emptyList()) to s.getOrDefault(emptyList())
        }
    }
    var viewing by remember { mutableStateOf<Pair<String, String>?>(null) }
    LoadContent(state, Modifier.fillMaxSize()) { (art, stills) ->
        if (art.isEmpty() && stills.isEmpty()) {
            EmptyState("No pictures", "MyAnimeList and AniList don't have any pictures or episode stills for this show.")
            return@LoadContent
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            contentPadding = listPadding,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (art.isNotEmpty()) {
                item(key = "art-title", span = { GridItemSpan(maxLineSpan) }) { GroupTitle("Pictures (${art.size})") }
                // Posters: three across.
                gridItems(art, key = { "art$it" }, span = { GridItemSpan(2) }) { url ->
                    AsyncImage(url, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.7f).clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable { viewing = url to title })
                }
            }
            if (stills.isNotEmpty()) {
                item(key = "stills-title", span = { GridItemSpan(maxLineSpan) }) { GroupTitle("Screenshots (${stills.size})") }
                // Episode stills are wide: two across, with the episode's name.
                gridItems(stills, key = { "still" + it.url }, span = { GridItemSpan(3) }) { s ->
                    Column(Modifier.clickable { viewing = s.url to s.title }) {
                        AsyncImage(s.url, null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp)).background(Kanbu.Card))
                        Text(s.title, color = Kanbu.Text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
    viewing?.let { (url, label) -> com.ricky.kanbu.ui.components.CoverViewer(url, label) { viewing = null } }
}
