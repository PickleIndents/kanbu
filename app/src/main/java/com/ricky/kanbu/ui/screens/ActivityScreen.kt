package com.ricky.kanbu.ui.screens

import com.ricky.kanbu.ui.components.swipeTabs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.anilist.ActivityItem
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.ErrorBox
import com.ricky.kanbu.ui.components.KanbuLoader
import com.ricky.kanbu.ui.components.KanbuTabs
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.ScreenLoader
import com.ricky.kanbu.ui.components.timeAgo
import com.ricky.kanbu.ui.theme.Kanbu

/**
 * A feed like AniList's Activity tab: Yours is your own list, newest change first (shown first);
 * Global is everyone's list updates on AniList, live.
 */
@Composable
fun ActivityScreen(onBack: () -> Unit, onOpenAnime: (Int) -> Unit, onSettings: () -> Unit = {}) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val connected by app.aniListAuth.loggedIn.collectAsState()
    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Activity", onBack = onBack) {
            if (tab == 2 || (tab == 1 && connected)) IconButton(onClick = { refresh++ }) { Icon(Icons.Filled.Refresh, "Refresh", tint = Color.White) }
        }
        // Yours comes first and opens by default.
        KanbuTabs(listOf("Yours", "Following", "Global"), tab, { tab = it })
        // Swipe sideways on the content to change tab.
        Column(Modifier.fillMaxSize().swipeTabs(3, tab) { tab = it }) {
            when (tab) {
                0 -> YourFeed(onOpenAnime)
                1 -> FollowingFeed(refresh, onOpenAnime, onSettings)
                else -> GlobalFeed(refresh, onOpenAnime)
            }
        }
    }
}

/** The people you follow on AniList; needs AniList connected in Settings. */
@Composable
private fun FollowingFeed(refresh: Int, onOpenAnime: (Int) -> Unit, onSettings: () -> Unit) {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val connected by app.aniListAuth.loggedIn.collectAsState()
    val token = app.aniListAuth.token
    if (!connected || token == null) {
        EmptyState(
            "See who you follow",
            "Connect AniList in Settings to see what the people you follow on AniList are watching.",
            action = "Open Settings", onAction = onSettings,
        )
        return
    }
    PagedFeed(refresh, onOpenAnime, empty = "No activity yet. Follow people on AniList and their updates show up here.") { page ->
        app.catalog.anilist.followingActivity(token, page)
    }
}

@Composable
private fun GlobalFeed(refresh: Int, onOpenAnime: (Int) -> Unit) {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    PagedFeed(refresh, onOpenAnime, empty = "Nothing to show right now.") { page -> app.catalog.globalActivity(page) }
}

/** A feed loaded a page at a time as you scroll; [refresh] starts it over. */
@Composable
private fun PagedFeed(refresh: Int, onOpenAnime: (Int) -> Unit, empty: String, load: suspend (page: Int) -> List<ActivityItem>) {
    val items = remember(refresh) { mutableStateListOf<ActivityItem>() }
    var page by remember(refresh) { mutableIntStateOf(1) }
    var loading by remember(refresh) { mutableStateOf(true) }
    var error by remember(refresh) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= items.size - 5 } ?: false } }

    // Loads [page]; reaching the end of the list asks for the next one.
    LaunchedEffect(refresh, page, retry) {
        loading = true
        error = null
        runCatching { load(page) }
            .onSuccess { new -> items.addAll(new.filter { n -> items.none { it.id == n.id } }) }
            .onFailure { error = it.message ?: "Couldn't load activity" }
        loading = false
    }
    LaunchedEffect(nearEnd, loading) {
        if (nearEnd && !loading && error == null && items.isNotEmpty() && page < 20) page++
    }
    LaunchedEffect(refresh) { if (refresh > 0) listState.scrollToItem(0) }

    when {
        items.isEmpty() && loading -> ScreenLoader()
        items.isEmpty() && error != null -> ErrorBox(error!!, { retry++ }, Modifier.fillMaxSize())
        items.isEmpty() -> EmptyState("Nothing here", empty)
        else -> LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.id }) { a -> ActivityCard(a) { a.animeMalId?.let(onOpenAnime) } }
            if (loading) item { Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { KanbuLoader(28.dp) } }
            if (error != null) item { ErrorBox(error!!, { retry++ }) }
        }
    }
}

@Composable
private fun YourFeed(onOpenAnime: (Int) -> Unit) {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val library by app.library.observeAll().collectAsState(initial = null)
    val loggedIn by app.auth.loggedIn.collectAsState()
    val list = library ?: return ScreenLoader()
    if (list.isEmpty()) {
        EmptyState(
            "Nothing here yet",
            if (loggedIn) "Update a show on your list and it shows up here." else "Sign in to MyAnimeList, or add shows to your list, to see your activity.",
        )
        return
    }
    val name = app.auth.username ?: "You"
    val avatar = app.auth.avatarUrl
    val feed = remember(list) { list.sortedByDescending { it.updatedAt }.take(100).map { it.toActivity(name, avatar) } }
    LazyColumn(
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(feed, key = { it.id }) { a -> ActivityCard(a, showCounts = false) { a.animeMalId?.let(onOpenAnime) } }
    }
}

/** Your list entry as a feed line, worded the way AniList words list updates. */
private fun LibraryEntry.toActivity(name: String, avatar: String?): ActivityItem {
    val action = when (ListStatus.of(status)) {
        ListStatus.WATCHING -> if (watched > 0) "Watched episode $watched of" else "Started watching"
        ListStatus.COMPLETED -> "Completed"
        ListStatus.ON_HOLD -> "Paused watching"
        ListStatus.DROPPED -> "Dropped"
        ListStatus.PLANNED -> "Plans to watch"
    }
    val seconds = if (updatedAt > 100_000_000_000L) updatedAt / 1000 else updatedAt
    return ActivityItem(animeId.toLong(), name, avatar, action, animeId, titleEnglish ?: title, imageUrl, seconds)
}

@Composable
private fun ActivityCard(a: ActivityItem, showCounts: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(6.dp)).background(Kanbu.Card).clickable(onClick = onClick),
    ) {
        AsyncImage(
            a.coverUrl, a.animeTitle, contentScale = ContentScale.Crop,
            modifier = Modifier.width(66.dp).height(96.dp).background(Kanbu.CardRaised),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(Kanbu.CardRaised), contentAlignment = Alignment.Center) {
                    if (a.avatarUrl != null) AsyncImage(a.avatarUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Icon(Icons.Filled.Person, null, tint = Kanbu.TextDim, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(a.userName, color = Kanbu.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(timeAgo(a.createdAt), color = Kanbu.TextDim, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                buildAnnotatedString {
                    append(a.action)
                    append(" ")
                    withStyle(SpanStyle(color = Kanbu.Accent, fontWeight = FontWeight.Medium)) { append(a.animeTitle) }
                },
                color = Kanbu.Text, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            if (showCounts && (a.likes > 0 || a.replies > 0)) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    if (a.replies > 0) Count(Icons.AutoMirrored.Filled.Chat, a.replies)
                    if (a.likes > 0) Count(Icons.Filled.Favorite, a.likes)
                }
            }
        }
    }
}

@Composable
private fun Count(icon: androidx.compose.ui.graphics.vector.ImageVector, n: Int) {
    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(n.toString(), color = Kanbu.TextDim, fontSize = 12.sp)
        Spacer(Modifier.width(4.dp))
        Icon(icon, null, tint = Kanbu.TextDim, modifier = Modifier.size(14.dp))
    }
}
