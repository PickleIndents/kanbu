@file:OptIn(ExperimentalMaterial3Api::class)

package com.ricky.kanbu.ui.screens

import com.ricky.kanbu.ui.components.swipeTabs
import com.ricky.kanbu.ui.components.OutlinedHeart
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.ricky.kanbu.ui.components.CardGrid
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTabs
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.ScreenTitle
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

@Composable
fun FavoritesScreen(
    onOpenAnime: (Int) -> Unit,
    onOpenCharacter: (id: Int, name: String, animeId: Int) -> Unit = { _, _, _ -> },
    onLogin: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val favorites by app.kanon.allFavorites().collectAsState(initial = emptyList())
    val notes by app.kanon.allNotes().collectAsState(initial = emptyList())
    val loggedIn by app.auth.loggedIn.collectAsState()
    val syncState by app.sync.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Favourites")
        if (!loggedIn) {
            com.ricky.kanbu.ui.components.SignInToSync("Favourite characters and episode notes", onLogin)
            return@Column
        }
        KanbuTabs(listOf("Characters ${favorites.size}", "Notes ${notes.size}", "Most favourited"), tab, { tab = it })
        // Swipe sideways on the content to change tab.
        Column(Modifier.fillMaxSize().swipeTabs(3, tab) { tab = it }) {

            when (tab) {
                0 -> if (favorites.isEmpty()) {
                    EmptyState("No favourite characters yet", "Open any show and tap the heart on a character to keep them here.")
                } else {
                    CardGrid(favorites, key = { it.characterId }, viewSwitch = false) { fav ->
                        CharacterCard(
                            name = fav.name,
                            subtitle = fav.animeTitle,
                            imageUrl = fav.imageUrl,
                            onClick = { onOpenCharacter(fav.characterId, fav.name, fav.animeId) },
                            badge = {
                                IconButton(
                                    onClick = { scope.launch { app.kanon.removeFavorite(fav.characterId) } },
                                    modifier = Modifier.padding(4.dp).size(32.dp),
                                ) { OutlinedHeart(Modifier.size(24.dp), "Remove from favourites") }
                            },
                        )
                    }
                }

                1 -> if (notes.isEmpty()) {
                    EmptyState("No episode notes yet", "Open a show and add a note to any episode. They're listed here, newest first.")
                } else {
                    LazyColumn(contentPadding = PaddingValues(8.dp)) {
                        items(notes, key = { "${it.animeId}-${it.episode}" }) { note ->
                            Column(
                                Modifier
                                    .padding(vertical = 4.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Kanbu.Card)
                                    .clickable { onOpenAnime(note.animeId) }
                                    .padding(12.dp)
                            ) {
                                Text("${note.animeTitle} · ${if (note.episode == 0) "Summary" else "Ep ${note.episode}"}", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(note.text, color = Kanbu.Text, fontSize = 14.sp)
                            }
                        }
                    }
                }

                else -> if (!loggedIn || !syncState.enabled) {
                    EmptyState(
                        "See who everyone loves",
                        "Sign in to MyAnimeList and turn on sync on the Profile tab to see the characters Kanbu users favourite most.",
                    )
                } else {
                    val top = rememberLoad("top") { app.sync.topFavorites(25) }
                    LoadContent(top) { list ->
                        if (list.isEmpty()) {
                            EmptyState("Nothing here yet", "Once people start favouriting characters, the most loved ones show up here.")
                        } else {
                            CardGrid(list, key = { it.characterId }, viewSwitch = false) { c ->
                                CharacterCard(
                                    name = c.name,
                                    subtitle = c.animeTitle,
                                    imageUrl = c.imageUrl,
                                    onClick = { onOpenCharacter(c.characterId, c.name, c.animeId) },
                                    badge = {
                                        Row(
                                            Modifier.padding(4.dp).clip(RoundedCornerShape(5.dp)).background(Kanbu.Heart)
                                                .padding(horizontal = 7.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Filled.Favorite, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            Spacer(Modifier.size(3.dp))
                                            Text(c.favoritedBy.toString(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    },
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
private fun CharacterCard(name: String, subtitle: String, imageUrl: String?, onClick: () -> Unit, badge: @Composable () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(2.dp),
        colors = CardDefaults.cardColors(containerColor = Kanbu.Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).background(Kanbu.CardRaised)) {
            AsyncImage(com.ricky.kanbu.data.jikan.hiResImage(imageUrl), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.TopEnd)) { badge() }
        }
        Text(name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Kanbu.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 5.dp))
        Text(subtitle, fontSize = 11.sp, color = Kanbu.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp))
    }
}
