package com.ricky.kanbu.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.BuildConfig
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.mal.MalAuth
import com.ricky.kanbu.ui.components.AccentButton
import com.ricky.kanbu.ui.components.ScreenTitle
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen() {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val loggedIn by app.auth.loggedIn.collectAsState()
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    var username by remember { mutableStateOf(app.auth.username) }
    var avatar by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }

    LaunchedEffect(loggedIn) {
        if (loggedIn) runCatching { app.mal.me() }.onSuccess {
            username = it.name
            avatar = it.picture
            app.auth.username = it.name
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Profile")

        Panel {
            Text("MyAnimeList", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(8.dp))
            when {
                !app.auth.isConfigured -> {
                    Text(
                        "Sign-in isn't set up in this build. Register an app at myanimelist.net/apiconfig " +
                            "(type: Android, redirect URL below), put the Client ID in local.properties as mal.clientId, and rebuild.",
                        color = Kanbu.TextDim, fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(MalAuth.REDIRECT_URI, fontFamily = FontFamily.Monospace, color = Kanbu.Accent, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Until then your list, notes and favourites are kept on this phone only.", color = Kanbu.TextDim, fontSize = 14.sp)
                }
                !loggedIn -> {
                    Text("Sign in to bring in your MyAnimeList list and keep it in sync.", color = Kanbu.TextDim, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    AccentButton("Sign in with MyAnimeList", onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, app.auth.startLogin()))
                    })
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            avatar, null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(Kanbu.CardRaised),
                        )
                        Spacer(Modifier.size(12.dp))
                        Column {
                            Text(username ?: "Signed in", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                            Text("Changes sync automatically", color = Kanbu.TextDim, fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentButton(if (syncing) "Syncing…" else "Sync now", onClick = {
                            if (syncing) return@AccentButton
                            syncing = true
                            scope.launch {
                                val result = app.library.sync()
                                syncing = false
                                Toast.makeText(context, result.fold({ "Synced $it shows" }, { it.message ?: "Sync failed" }), Toast.LENGTH_SHORT).show()
                            }
                        })
                        TextButton(onClick = { app.auth.logout(); username = null; avatar = null }) {
                            Text("Sign out", color = Kanbu.Reddish)
                        }
                    }
                }
            }
        }

        Panel {
            Text("Your list", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(8.dp))
            ListStatus.entries.forEach { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(10.dp).clip(CircleShape).background(Kanbu.statusColor(s)))
                    Spacer(Modifier.size(10.dp))
                    Text(s.label, color = Kanbu.Text, modifier = Modifier.weight(1f))
                    Text(library.count { it.status == s.key }.toString(), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            val episodes = library.sumOf { it.watched }
            Spacer(Modifier.height(6.dp))
            Text("$episodes episodes watched", color = Kanbu.TextDim, fontSize = 13.sp)
        }

        Panel {
            Text("About", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text(
                "Kanbu ${BuildConfig.VERSION_NAME}. Anime data from Jikan (unofficial MyAnimeList API). " +
                    "Look inspired by AnYme; notes and favourites inspired by its Kanon server.",
                color = Kanbu.TextDim, fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(2.dp))
            .background(Kanbu.Card)
            .padding(14.dp)
    ) { content() }
}
