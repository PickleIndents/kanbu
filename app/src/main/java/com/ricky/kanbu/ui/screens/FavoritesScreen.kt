@file:OptIn(ExperimentalMaterial3Api::class)

package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import com.ricky.kanbu.ui.components.ScreenTitle
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

/** Kanon's two features, kept on the phone: favourite characters and episode notes. */
@Composable
fun FavoritesScreen(onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val favorites by app.favorites.all().collectAsState(initial = emptyList())
    val notes by app.notes.all().collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Favourites")
        KanbuTabs(listOf("Characters ${favorites.size}", "Notes ${notes.size}"), tab, { tab = it })

        if (tab == 0) {
            if (favorites.isEmpty()) {
                EmptyState("No favourite characters yet", "Open any show and tap the heart on a character to keep them here.")
            } else {
                CardGrid(favorites, key = { it.characterId }) { fav ->
                    Card(
                        onClick = { onOpenAnime(fav.animeId) },
                        shape = RoundedCornerShape(2.dp),
                        colors = CardDefaults.cardColors(containerColor = Kanbu.Card),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).background(Kanbu.CardRaised)) {
                            AsyncImage(fav.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            IconButton(
                                onClick = { scope.launch { app.favorites.delete(fav.characterId) } },
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).clip(CircleShape).background(Kanbu.Heart),
                            ) { Icon(Icons.Filled.Favorite, contentDescription = "Remove from favourites", tint = Color.White, modifier = Modifier.size(16.dp)) }
                        }
                        Text(fav.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Kanbu.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 5.dp))
                        Text(fav.animeTitle, fontSize = 11.sp, color = Kanbu.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp))
                    }
                }
            }
        } else {
            if (notes.isEmpty()) {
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
                            Text("${note.animeTitle} · Ep ${note.episode}", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(note.text, color = Kanbu.Text, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}
