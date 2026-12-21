package com.ricky.kanbu.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

/** The anime a long-press menu is for; [anime] saves a lookup when the card already has the full show. */
data class MenuTarget(val malId: Int, val title: String, val anime: Anime? = null)

enum class AnimeMenuKind {
    /** Discover and search: open, add to the list (or move it), bookmark, share, copy the title. */
    BROWSE,
    /** Your own list: +1 episode, open, bookmark, share, put on hold, drop, remove, copy the title. */
    LIBRARY,
}

private fun ListStatus.menuLabel() = when (this) {
    ListStatus.PLANNED -> "Plan to Watch"
    ListStatus.ON_HOLD -> "On Hold"
    else -> label
}


/** One row of the "Pick an Action" dialog. */
private data class MenuAction(val label: String, val onClick: () -> Unit)

/**
 * Long-press menu for anime cards: the app's "Pick an Action" dialog. Returns the opener to pass as a card's onLongClick.
 * When browsing, a long press adds a show that isn't on the list to Plan to Watch, and says so when it already is.
 * Changes save straight away (the anime page's Update button is only for edits made on that page).
 */
@Composable
fun rememberAnimeMenu(kind: AnimeMenuKind = AnimeMenuKind.BROWSE, onOpen: (Int) -> Unit): (MenuTarget) -> Unit {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<MenuTarget?>(null) }
    var confirmRemove by remember { mutableStateOf<MenuTarget?>(null) }
    val haptics = rememberHaptics()

    target?.let { t ->
        val entry by app.library.observe(t.malId).collectAsState(initial = null)
        val bookmarks by app.settings.bookmarks.collectAsState()
        val bookmarked = bookmarks.any { it.malId == t.malId }
        val pinnedTop by app.marks.pinned.collectAsState(initial = emptyMap())
        val current = entry?.let { ListStatus.of(it.status) }
        suspend fun full(): Anime = t.anime ?: app.catalog.anime(t.malId)
        fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        val bookmark = MenuAction(if (bookmarked) "Remove From Bookmarks" else "Add To Bookmarks") {
            scope.launch {
                runCatching { app.settings.toggleBookmark(full()) }
                    .onSuccess { toast(if (bookmarked) "Removed from Bookmarks" else "Added to Bookmarks") }
                    .onFailure { toast("Couldn't bookmark: ${it.message}") }
            }
        }
        val remove = MenuAction("Remove From Library") { confirmRemove = t }

        val actions = buildList {
            if (kind == AnimeMenuKind.LIBRARY) {
                val e = entry
                if (e != null && (e.totalEpisodes == null || e.totalEpisodes <= 0 || e.watched < e.totalEpisodes)) add(MenuAction("+1 Episode") {
                    scope.launch {
                        app.library.observe(t.malId).first()?.let { latest ->
                            app.library.setProgress(latest, latest.watched + 1)
                            toast("Episode ${latest.watched + 1} watched")
                        }
                    }
                })
                add(MenuAction("Open") { onOpen(t.malId) })
                // Move To Top is kept on Kanbu's sync server, so it's there only when signed in.
                if (app.auth.loggedIn.value) add(MenuAction("Move To Top") {
                    scope.launch { app.marks.moveToTop(t.malId, t.title, entry?.imageUrl ?: t.anime?.imageUrl); toast("Moved to the top") }
                })
                if (app.auth.loggedIn.value && t.malId in pinnedTop) add(MenuAction("Remove From Top") {
                    scope.launch { app.marks.removeFromTop(t.malId); toast("Back in sort order") }
                })
                add(bookmark)
                add(MenuAction("Share") { shareAnime(context, t) })
                fun moveTo(status: ListStatus) = scope.launch {
                    app.library.observe(t.malId).first()?.let { latest -> app.library.setStatus(latest, status); toast("Moved to ${status.menuLabel()}") }
                }
                // Only for shows still being watched or planned.
                if (current == ListStatus.WATCHING || current == ListStatus.PLANNED) {
                    add(MenuAction("Put On Hold") { moveTo(ListStatus.ON_HOLD) })
                    add(MenuAction("Drop") { moveTo(ListStatus.DROPPED) })
                }
                add(remove)
                add(MenuAction("Copy Title To Clipboard") { copyTitle(context, t.title) })
            } else {
                add(MenuAction("Open") { onOpen(t.malId) })
                ListStatus.entries.filter { it != current }.forEach { s ->
                    add(MenuAction(if (current == null) "Add To ${s.menuLabel()}" else "Move To ${s.menuLabel()}") {
                        scope.launch {
                            runCatching {
                                val latest = app.library.observe(t.malId).first()
                                if (latest == null) app.library.add(full(), s)
                                else {
                                    // Completed fills every episode, so make sure the total is known first.
                                    val total = latest.totalEpisodes?.takeIf { it > 0 } ?: if (s == ListStatus.COMPLETED) runCatching { full().episodes }.getOrNull() else null
                                    app.library.setStatus(latest.copy(totalEpisodes = total), s)
                                }
                            }.onSuccess { toast("${if (current == null) "Added to" else "Moved to"} ${s.menuLabel()}") }
                                .onFailure { toast("Couldn't update: ${it.message}") }
                        }
                    })
                }
                add(bookmark)
                add(MenuAction("Share") { shareAnime(context, t) })
                if (current != null) add(remove)
                add(MenuAction("Copy Title To Clipboard") { copyTitle(context, t.title) })
            }
        }
        AlertDialog(
            onDismissRequest = { target = null },
            containerColor = Kanbu.Card,
            title = { Text("Pick an Action", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    actions.forEach { a ->
                        Text(
                            a.label, color = Kanbu.Text, fontSize = 17.sp,
                            modifier = Modifier.fillMaxWidth().clickable { haptics.tick(); target = null; a.onClick() }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = {},
        )
    }

    confirmRemove?.let { t ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            containerColor = Kanbu.Card,
            title = { Text("Remove from your list?", color = Color.White) },
            text = { Text("${t.title} will be removed from your list${if (app.auth.loggedIn.value) " and from MyAnimeList" else ""}.", color = Kanbu.Text) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = null
                    app.pendingEdits.set(t.malId, null)
                    scope.launch { app.library.remove(t.malId) }
                    Toast.makeText(context, "Removed from your list", Toast.LENGTH_SHORT).show()
                }) { Text("Remove", color = Kanbu.Reddish) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancel", color = Kanbu.TextDim) } },
        )
    }

    return remember(kind) {
        { t: MenuTarget ->
            if (kind == AnimeMenuKind.LIBRARY) target = t
            else scope.launch {
                // Browsing: a show not on the list goes straight to Plan to Watch; one already on it just says so.
                app.library.observe(t.malId).first()?.let { e ->
                    val status = ListStatus.of(e.status).menuLabel()
                    Toast.makeText(context, "You've already added this to your library ($status)", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                runCatching { app.library.add(t.anime ?: app.catalog.anime(t.malId), ListStatus.PLANNED) }
                    .onSuccess { Toast.makeText(context, "Added ${t.title} to Plan to Watch", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, "Couldn't add: ${it.message}", Toast.LENGTH_SHORT).show() }
            }
        }
    }
}

private fun shareAnime(context: Context, t: MenuTarget) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${t.title} https://myanimelist.net/anime/${t.malId}")
    runCatching { context.startActivity(Intent.createChooser(send, "Share")) }
}

private fun copyTitle(context: Context, title: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Title", title))
    Toast.makeText(context, "Title copied", Toast.LENGTH_SHORT).show()
}
