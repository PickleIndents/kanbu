package com.ricky.kanbu.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.Level
import com.ricky.kanbu.data.ListStatus

/** The user's current level, from the same XP the Stats tab shows; null until the list has loaded. */
@Composable
fun rememberCurrentLevel(): Int? {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val library by app.library.observeAll().collectAsState(initial = null)
    val notes by app.kanon.allNotes().collectAsState(initial = null)
    val favorites by app.kanon.allFavorites().collectAsState(initial = null)
    val list = library ?: return null
    val xp = Level.xpOf(list.sumOf { it.watched }, list.count { it.status == ListStatus.COMPLETED.key }, notes?.size ?: return null, favorites?.size ?: return null)
    return Level.from(xp).level
}

/**
 * The number on the Stats tab: 1 while signed out (a nudge to sign in), plus one for each level gained since Stats
 * was last opened. The first time, the current level counts as seen, so nobody starts with a pile of old level-ups.
 */
@Composable
fun rememberStatsBadge(): Int {
    val app = LocalContext.current.let { remember { it.appContainer() } }
    val loggedIn by app.auth.loggedIn.collectAsState()
    val seen by app.settings.seenLevel.collectAsState()
    val level = rememberCurrentLevel()
    LaunchedEffect(seen, level) { if (seen < 0 && level != null) app.settings.setSeenLevel(level) }
    // Levels come from synced notes and favourites too, so level-ups count only when signed in.
    val levelUps = if (!loggedIn || seen < 0 || level == null) 0 else (level - seen).coerceAtLeast(0)
    return levelUps + if (loggedIn) 0 else 1
}
