package com.ricky.kanbu.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.search.AudioChoice
import com.ricky.kanbu.data.search.SkipTimes
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Fallback when AniSkip has no times for the episode: an anime opening is 1:30 including its
 * title card, so 85 s skips the song; the button shows during the first 6 minutes (cold opens
 * push the opening back).
 */
private const val INTRO_SKIP_MS = 85_000L
private const val INTRO_WINDOW_MS = 6 * 60_000L
private const val DOUBLE_TAP_SEEK_MS = 10_000L
/** How far through an episode counts as watched (the rest is usually the ending and preview). */
private const val WATCHED_FRACTION = 0.85
private const val PLAYER_PREFS = "kanbu_player"

/**
 * Full-screen player for a debrid stream: landscape, system bars hidden, the screen kept on.
 *
 * On top of ExoPlayer's controls: double-tap either side to jump 10 s, "Skip opening" / "Skip ending"
 * buttons while those play (times from AniSkip; a plain "Skip intro +1:25" when it has none),
 * Japanese audio with English subtitles picked by default (English audio after a dub search),
 * resume where you stopped, and, for episodes found from an anime page ([animeId] and [episode]
 * set), your MAL progress moves to that episode once you're 85% through.
 * "Open in another app" hands the stream to VLC, MX Player or any video player.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(url: String, title: String, animeId: Int = 0, episode: Int = 0, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(PLAYER_PREFS, Context.MODE_PRIVATE) }
    // Links from debrid services change every time, so resume by show + episode (or by title).
    val resumeKey = remember { if (animeId > 0 && episode > 0) "pos:$animeId:$episode" else "pos:title:${title.hashCode()}" }
    val tracksForEpisode = animeId > 0 && episode > 0

    var error by remember { mutableStateOf<String?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var markedWatched by remember { mutableStateOf(false) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    // Double-tap feedback: which side (-1 left, 1 right) and a counter so repeated taps re-trigger it.
    var seekSide by remember { mutableIntStateOf(0) }
    var seekTick by remember { mutableIntStateOf(0) }
    // Opening/ending times from AniSkip, for episodes played from an anime page.
    var skipTimes by remember { mutableStateOf<SkipTimes?>(null) }
    LaunchedEffect(animeId, episode) {
        if (animeId > 0 && episode > 0) skipTimes = app.aniSkip.times(animeId, episode)
    }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            // Default tracks: Japanese audio + English subtitles, or English audio after a dub search.
            val dub = tracksForEpisode && app.episodes.audio == AudioChoice.DUB
            trackSelectionParameters = trackSelectionParameters.buildUpon().apply {
                if (dub) {
                    setPreferredAudioLanguages("en", "eng")
                } else {
                    setPreferredAudioLanguages("ja", "jpn")
                    setPreferredTextLanguages("en", "eng")
                    setSelectUndeterminedTextLanguage(true)
                }
            }.build()
            setMediaItem(MediaItem.fromUri(url))
            val saved = prefs.getLong(resumeKey, 0L)
            if (saved > 10_000L) seekTo(saved)
            prepare()
            playWhenReady = true
        }
    }

    fun savePosition() {
        val pos = player.currentPosition
        val dur = player.duration
        // Nothing worth resuming at the very start, or in the last minute (ending, preview).
        if (pos < 10_000L || (dur > 0 && pos > dur - 60_000L)) prefs.edit().remove(resumeKey).apply()
        else prefs.edit().putLong(resumeKey, pos).apply()
    }

    fun openExternally() {
        player.pause()
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*").putExtra("title", title)
        try {
            context.startActivity(Intent.createChooser(intent, "Open with"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No other video player installed. VLC is free on the Play Store.", Toast.LENGTH_LONG).show()
        }
    }

    fun seekBy(deltaMs: Long) {
        val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, dur))
    }

    // Saved position on resume
    LaunchedEffect(Unit) {
        val saved = prefs.getLong(resumeKey, 0L)
        if (saved > 10_000L) Toast.makeText(context, "Resuming at ${formatTime(saved)}", Toast.LENGTH_SHORT).show()
    }

    // Every second: track the position, save it every 5 s, and mark the episode watched at 85%.
    LaunchedEffect(player) {
        var ticks = 0
        while (true) {
            delay(1000)
            position = player.currentPosition
            val dur = player.duration
            if (++ticks % 5 == 0 && player.isPlaying) savePosition()
            if (!markedWatched && tracksForEpisode && dur > 0 && position >= dur * WATCHED_FRACTION) {
                markedWatched = true
                scope.launch {
                    val entry = app.library.observe(animeId).first()
                    // Only shows on your list, and only forward: rewatching an old episode changes nothing.
                    if (entry != null && entry.watched < episode) {
                        app.library.setProgress(entry, episode)
                        Toast.makeText(context, "Episode $episode marked as watched", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // Hide the double-tap feedback shortly after the last tap.
    LaunchedEffect(seekTick) {
        if (seekTick > 0) {
            delay(650)
            seekSide = 0
        }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = "Can't play this file (${e.errorCodeName}). Its video or audio format may not be supported on this phone."
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) prefs.edit().remove(resumeKey).apply()
            }
        }
        player.addListener(listener)
        val window = activity?.window
        val oldOrientation = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insets = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            if (player.playbackState != Player.STATE_ENDED) savePosition()
            player.removeListener(listener)
            player.release()
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insets?.show(WindowInsetsCompat.Type.navigationBars())
            activity?.requestedOrientation = oldOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    this.player = player
                    setShowSubtitleButton(true)
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> controlsVisible = v == android.view.View.VISIBLE })
                    playerView = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Double-tap zones on the left and right thirds, clear of the title bar, the centre
        // play/pause buttons and the bottom time bar. A single tap shows or hides the controls.
        Row(Modifier.fillMaxSize().padding(top = 64.dp, bottom = 96.dp)) {
            listOf(-1, 0, 1).forEach { side ->
                val zone = Modifier.weight(if (side == 0) 0.3f else 0.35f).fillMaxHeight()
                if (side == 0) {
                    Spacer(zone)
                } else {
                    Box(
                        zone.pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    playerView?.let { v -> if (v.isControllerFullyVisible) v.hideController() else v.showController() }
                                },
                                onDoubleTap = {
                                    seekBy(side * DOUBLE_TAP_SEEK_MS)
                                    seekSide = side
                                    seekTick++
                                },
                            )
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (seekSide == side) {
                            Text(
                                if (side < 0) "« 10s" else "10s »",
                                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0x88000000)).padding(horizontal = 18.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        // Title bar shows and hides with the player's controls.
        if (controlsVisible || error != null) {
            Row(Modifier.fillMaxWidth().background(Color(0x88000000)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Text(
                    title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = ::openExternally) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in another app", tint = Color.White) }
            }
        }

        // Skip buttons. With AniSkip times: "Skip opening"/"Skip ending" only while those play,
        // controls up or not. Without: "Skip intro +1:25" while the controls are up, early on.
        val skip = skipTimes
        val skipButton: Pair<String, Long>? = when {
            error != null -> null
            skip?.opening?.let { position in it } == true -> "Skip opening" to skip.opening!!.last
            skip?.ending?.let { position in it } == true -> "Skip ending" to skip.ending!!.last
            skip == null && controlsVisible && position in 1 until INTRO_WINDOW_MS -> "Skip intro +1:25" to position + INTRO_SKIP_MS
            else -> null
        }
        skipButton?.let { (label, target) ->
            Button(
                onClick = { player.seekTo(target.coerceAtMost(player.duration.takeIf { it > 0 } ?: target)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 96.dp),
                shape = RoundedCornerShape(4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xCC000000), contentColor = Color.White),
            ) { Text(label, fontWeight = FontWeight.Bold) }
        }

        error?.let {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xCC000000)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(it, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = ::openExternally,
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Kanbu.Primary, contentColor = Color.White),
                ) { Text("Open in VLC / MX Player", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** 754000 -> "12:34", 3754000 -> "1:02:34" */
private fun formatTime(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
