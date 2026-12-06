package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.blog.BlogPost
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.LinkText
import com.ricky.kanbu.ui.components.Load
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.openInAppBrowser
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Short posts about the app and anything else worth sharing, newest first. */
@Composable
fun BlogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val posts = rememberLoad("blog") { app.blog.posts() }
    // Opening the page counts as reading what's there, which clears the side menu's dot.
    (posts.load as? Load.Ok)?.value?.let { list -> LaunchedEffect(list) { app.blog.markSeen(list) } }
    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Blog", onBack = onBack)
        LoadContent(posts, Modifier.fillMaxSize(), fullScreen = true) { list ->
            if (list.isEmpty()) EmptyState("No posts yet", "News and updates about Kanbu will show up here.")
            else LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(list, key = { it.id }) { post -> PostCard(post) { url -> openInAppBrowser(context, url) } }
            }
        }
    }
}

@Composable
private fun PostCard(post: BlogPost, onLink: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Kanbu.Card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (post.tag.isNotBlank()) {
                Text(
                    post.tag, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Kanbu.Primary).padding(horizontal = 7.dp, vertical = 2.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(prettyDate(post.date), color = Kanbu.TextDim, fontSize = 12.sp)
        }
        Text(post.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
        Text(post.body.trim(), color = Kanbu.Text, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 6.dp))
        post.link?.takeIf { it.startsWith("https://") }?.let { url ->
            Spacer(Modifier.padding(top = 8.dp))
            LinkText("Read more", { onLink(url) }, color = Kanbu.Accent)
        }
    }
}

private fun prettyDate(date: String): String = runCatching {
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
}.getOrDefault(date)
