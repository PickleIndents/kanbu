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
import com.ricky.kanbu.data.NewsItem
import com.ricky.kanbu.data.Song
import com.ricky.kanbu.data.VideoItem
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu

private val listPadding = PaddingValues(start = 7.dp, end = 7.dp, top = 8.dp, bottom = 24.dp)

@Composable
private fun GroupTitle(text: String) {
    Text(text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 5.dp, top = 10.dp, bottom = 6.dp))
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
