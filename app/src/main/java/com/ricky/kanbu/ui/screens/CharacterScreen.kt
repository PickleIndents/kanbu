package com.ricky.kanbu.ui.screens

import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ContentFilter
import com.ricky.kanbu.data.anilist.CharacterInfo
import com.ricky.kanbu.data.anilist.CharacterVoice
import com.ricky.kanbu.ui.components.CardBadge
import com.ricky.kanbu.ui.components.CoverCard
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.SectionCard
import com.ricky.kanbu.ui.components.openInAppBrowser
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

/**
 * A character's own page, from AniList: picture, names, facts, description (spoilers hidden until asked),
 * the anime they appear in and their voice actors. [characterId] is Kanbu's character ID.
 */
@Composable
fun CharacterScreen(characterId: Int, name: String, animeId: Int, onBack: () -> Unit, onOpenAnime: (Int) -> Unit, onLogin: () -> Unit = {}) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val info = rememberLoad("character", characterId) { app.catalog.character(characterId, name, animeId) }
    Column(Modifier.fillMaxSize()) {
        KanbuTopBar(name, onBack = onBack)
        LoadContent(info, Modifier.fillMaxSize(), fullScreen = true) { c ->
            CharacterContent(c, characterId, animeId, onOpenAnime, onLogin)
        }
    }
}

@Composable
private fun CharacterContent(c: CharacterInfo, characterId: Int, animeId: Int, onOpenAnime: (Int) -> Unit, onLogin: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val favoriteIds by app.kanon.favoriteIds().collectAsState(initial = emptyList())
    val loggedIn by app.auth.loggedIn.collectAsState()
    // Favourites live on Kanbu's sync server: signed out, the heart is empty and asks you to sign in.
    val favorite = loggedIn && characterId in favoriteIds
    val appearances = c.appearances.filter { ContentFilter.allows(it.isAdult) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 80.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            AsyncImage(
                c.imageUrl, c.name, contentScale = ContentScale.Crop,
                modifier = Modifier.width(130.dp).height(195.dp).clip(RoundedCornerShape(6.dp)).background(Kanbu.CardRaised),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
                c.nativeName?.let { Text(it, color = Kanbu.TextDim, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp)) }
                if (c.alternativeNames.isNotEmpty()) {
                    Text(
                        c.alternativeNames.joinToString(", "), color = Kanbu.TextDim, fontSize = 13.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (!loggedIn) {
                                android.widget.Toast.makeText(context, "Sign in to MyAnimeList to save favourite characters", android.widget.Toast.LENGTH_SHORT).show()
                                onLogin()
                                return@IconButton
                            }
                            scope.launch {
                                if (favorite) app.kanon.removeFavorite(characterId)
                                else {
                                    val from = appearances.firstOrNull { it.malId == animeId } ?: appearances.firstOrNull()
                                    app.kanon.addFavorite(characterId, from?.malId ?: animeId, from?.title.orEmpty(), c.name, c.imageUrl)
                                }
                            }
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            if (favorite) "Remove from favorites" else "Add to favorites",
                            tint = if (favorite) Kanbu.Heart else Color.White, modifier = Modifier.size(28.dp),
                        )
                    }
                    if (c.favourites > 0) {
                        Text("${"%,d".format(c.favourites)} on AniList", color = Kanbu.TextDim, fontSize = 13.sp)
                    }
                }
                c.siteUrl?.let { url ->
                    Row(
                        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(4.dp)).clickable { openInAppBrowser(context, url) }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = Kanbu.Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("AniList", color = Kanbu.Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        if (c.facts.isNotEmpty()) {
            SectionCard("Details") {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    c.facts.forEach { f ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(f.label, color = Kanbu.TextDim, fontSize = 14.sp, modifier = Modifier.width(110.dp))
                            Text(f.value, color = Kanbu.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (c.aboutWithSpoilers.isNotBlank()) {
            val hasSpoilers = c.about != c.aboutWithSpoilers
            var spoilers by rememberSaveable { mutableStateOf(false) }
            SectionCard(
                "About",
                link = if (hasSpoilers) (if (spoilers) "Hide spoilers" else "Show spoilers") else null,
                onLink = { spoilers = !spoilers },
            ) {
                Text(
                    if (spoilers) c.aboutWithSpoilers else c.about.ifBlank { "Everything here is a spoiler." },
                    color = Kanbu.Text, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }

        if (appearances.isNotEmpty()) {
            SectionCard("Appears in") {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(appearances, key = { it.malId ?: it.title }) { a ->
                        CoverCard(
                            title = a.title,
                            imageUrl = a.imageUrl,
                            onClick = { a.malId?.let(onOpenAnime) },
                            badge = a.role.takeIf { it.isNotEmpty() }?.let { CardBadge(it) },
                            type = a.type,
                        )
                    }
                }
            }
        }

        if (c.voiceActors.isNotEmpty()) {
            SectionCard("Voiced by") {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(c.voiceActors, key = { it.name + it.language }) { VoiceTile(it) }
                }
            }
        }
    }
}

@Composable
private fun VoiceTile(v: CharacterVoice) {
    Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Kanbu.CardRaised), contentAlignment = Alignment.Center) {
            if (v.imageUrl != null) AsyncImage(v.imageUrl, v.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Filled.Person, null, tint = Kanbu.TextDim)
        }
        // Centred under the photo; always two lines tall so every tile's language sits on the same line.
        Text(
            v.name, color = Kanbu.Text, fontSize = 12.sp, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
        Text(v.language, color = Kanbu.TextDim, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}
