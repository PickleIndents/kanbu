package com.ricky.kanbu.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.Load
import com.ricky.kanbu.ui.components.LoadContent
import com.ricky.kanbu.ui.components.ScreenTitle
import com.ricky.kanbu.ui.components.rememberLoad
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val byId = library.associateBy { it.animeId }

    // Search as you type, after a short pause (Jikan needs at least 3 characters).
    LaunchedEffect(text) {
        delay(600)
        if (text.trim().length >= 3) query = text.trim()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Search")
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            placeholder = { Text("Frieren, One Piece, Bocchi…") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (text.isNotEmpty()) IconButton(onClick = { text = ""; query = "" }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(6.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (text.isNotBlank()) query = text.trim()
                focus.clearFocus()
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Kanbu.Card,
                unfocusedContainerColor = Kanbu.Card,
                focusedBorderColor = Kanbu.Accent,
                unfocusedBorderColor = Color.Transparent,
                cursorColor = Kanbu.Accent,
                focusedLeadingIconColor = Kanbu.Accent,
                unfocusedLeadingIconColor = Kanbu.TextDim,
                focusedPlaceholderColor = Kanbu.TextDim,
                unfocusedPlaceholderColor = Kanbu.TextDim,
            ),
        )

        Box(Modifier.fillMaxSize().padding(top = 4.dp)) {
            if (query.isBlank()) {
                EmptyState("Search for a show", "Type at least 3 letters. Results are sorted by popularity.")
            } else {
                val state = rememberLoad(query) { app.catalog.search(query).distinctBy { it.malId } }
                val load = state.load
                if (load is Load.Ok && load.value.isEmpty()) {
                    EmptyState("No results", "Nothing matched \"$query\". Try a different spelling or the Japanese title.")
                } else {
                    LoadContent(state) { list -> AnimeGrid(list, byId, onOpenAnime) }
                }
            }
        }
    }
}
