package com.ricky.kanbu.ui.screens

import com.ricky.kanbu.ui.components.swipeTabs
import com.ricky.kanbu.ui.components.shown
import com.ricky.kanbu.data.titles
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.alerts.EpisodeAlerts
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTabs
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.ToolbarTextAction
import com.ricky.kanbu.ui.components.countdown
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
private val DATE_FORMAT = DateTimeFormatter.ofPattern("MMMM dd HH:mm", Locale.ENGLISH)

@Composable
fun CalendarScreen(onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val todayTab = 2 + (LocalDate.now().dayOfWeek.value - 1)
    var tab by rememberSaveable { mutableStateOf(1) }
    // Bumped when a bell is tapped so the rows re-read their state.
    var bellVersion by remember { mutableIntStateOf(0) }

    val myIds = library
        .filter { it.status == ListStatus.WATCHING.key || it.status == ListStatus.PLANNED.key }
        .map { it.animeId }
        .sorted()
    val onListIds = myIds.toSet()

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Calendar") { ToolbarTextAction("Today") { tab = todayTab } }
        KanbuTabs(listOf("All", "My Shows") + DAYS.map { it.replaceFirstChar { c -> c.uppercase() } }, tab, { tab = it })
        // Swipe sideways on the content to change tab.
        Column(Modifier.fillMaxSize().swipeTabs(2 + DAYS.size, tab) { tab = it }) {

            val state = rememberLoad(tab, if (tab == 1) myIds else null) {
                when (tab) {
                    0 -> app.catalog.airingThisWeek()
                    1 -> app.catalog.airingFor(myIds)
                    else -> app.catalog.schedule(DAYS[tab - 2])
                }
            }
            Box(Modifier.fillMaxSize()) {
                LoadContent(state, fullScreen = true) { list ->
                    if (list.isEmpty()) {
                        EmptyState("", if (tab == 1) "Nothing to find here, come back later\n¯\\_(ツ)_/¯" else "No episodes found for this day.")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(start = 9.dp, end = 9.dp, top = 9.dp, bottom = 16.dp)) {
                            items(list, key = { it.malId }) { anime ->
                                val subscribed = remember(bellVersion, anime.malId) {
                                    EpisodeAlerts.isSubscribed(context, anime.malId, anime.malId in onListIds)
                                }
                                CalendarRow(
                                    anime = anime,
                                    subscribed = subscribed,
                                    onBell = {
                                        EpisodeAlerts.setSubscribed(context, anime.malId, !subscribed)
                                        bellVersion++
                                    },
                                    onClick = { onOpenAnime(anime.malId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarRow(anime: Anime, subscribed: Boolean, onBell: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.padding(bottom = 10.dp).fillMaxWidth().height(110.dp)
            .clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick),
    ) {
        Box(Modifier.width(90.dp).fillMaxHeight().background(Kanbu.CardRaised)) {
            AsyncImage(anime.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            anime.nextEpisode?.let { ep ->
                Text(
                    "EP$ep",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(5.dp)
                        .clip(RoundedCornerShape(3.dp)).background(Kanbu.Badge).padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 4.dp)) {
            Row {
                Text(
                    anime.titles().shown(),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 22.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onBell, modifier = Modifier.size(35.dp)) {
                    Icon(
                        if (subscribed) Icons.Filled.Notifications else Icons.Outlined.NotificationsNone,
                        contentDescription = if (subscribed) "Turn off episode alerts" else "Notify me about new episodes",
                        tint = if (subscribed) Kanbu.Accent else Color.White,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            val at = anime.nextAiringAt
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    at?.let { Instant.ofEpochSecond(it).atZone(ZoneId.systemDefault()).format(DATE_FORMAT) } ?: anime.broadcast?.string ?: "",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f),
                )
                if (at != null) Text(countdown(at), color = Kanbu.Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
