package com.ricky.kanbu.ui.screens

import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Lock
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.ricky.kanbu.MainActivity
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.search.AudioChoice
import com.ricky.kanbu.data.search.SkipTimes
import com.ricky.kanbu.data.subs.SubtitleResult
import com.ricky.kanbu.ui.browser.WebStreams
import com.ricky.kanbu.ui.components.OutlineChip
import com.ricky.kanbu.ui.player.DragTarget
import com.ricky.kanbu.ui.player.PipState
import com.ricky.kanbu.ui.player.PlayerGestureFrame
import com.ricky.kanbu.ui.player.PlayerGestureListener
import com.ricky.kanbu.ui.player.SeekBarMarks
import com.ricky.kanbu.ui.player.SubBackground
import com.ricky.kanbu.ui.player.SubColor
import com.ricky.kanbu.ui.player.SubPosition
import com.ricky.kanbu.ui.player.SubSize
import com.ricky.kanbu.ui.player.SubtitleStyle
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val DOUBLE_TAP_SEEK_MS = 10_000L
/** How far through an episode counts as watched (the rest is usually the ending and preview). */
private const val WATCHED_FRACTION = 0.85
private const val PLAYER_PREFS = "kanbu_player"

@Composable
private fun LockButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    Box(
        modifier.padding(end = 16.dp).size(48.dp).clip(CircleShape).background(Color(0x99000000)).clickable { haptics.tick(); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp)) }
}

/** Fit shows "enter fullscreen"; zoom and stretch fill the screen, so they show "exit". */
private fun fitIcon(f: Fit) =
    if (f == Fit.FIT) androidx.media3.ui.R.drawable.exo_styled_controls_fullscreen_enter else androidx.media3.ui.R.drawable.exo_styled_controls_fullscreen_exit

private enum class Fit(val label: String, val mode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    ZOOM("Zoom", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    STRETCH("Stretch", AspectRatioFrameLayout.RESIZE_MODE_FILL),
}

/**
 * MAL progress moves to [episode] at 85% only when [animeId] and [episode] are set.
 * [webStream]: id of a video caught by the in-app browser, played with the headers its site's server checks.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    url: String,
    title: String,
    animeId: Int = 0,
    episode: Int = 0,
    webStream: String = "",
    onBack: () -> Unit,
    /** Plays another episode in this player (replacing this one); null hides Next Episode. */
    onNext: ((url: String, title: String, episode: Int) -> Unit)? = null,
    /** Closes the player without reopening the site's page (Next Episode opens the next page itself). */
    onLeave: () -> Unit = onBack,
) {
    val context = LocalContext.current
    val web = remember { WebStreams.get(webStream) }
    if (web != null) BackHandler { onBack() }
    val webSubs = remember {
        web?.subtitles.orEmpty().mapIndexed { i, s ->
            val path = Uri.parse(s.url).path.orEmpty().lowercase()
            val mime = when {
                path.endsWith(".ass") -> MimeTypes.TEXT_SSA
                path.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
                else -> MimeTypes.TEXT_VTT
            }
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(s.url)).setMimeType(mime).setLabel(s.label)
                .setSelectionFlags(if (i == 0) C.SELECTION_FLAG_DEFAULT else 0).build()
        }
    }

    fun mediaItem(extraSubs: List<MediaItem.SubtitleConfiguration> = emptyList()): MediaItem =
        MediaItem.Builder().setUri(url).apply {
            if (web?.hls == true) setMimeType(MimeTypes.APPLICATION_M3U8)
            setSubtitleConfigurations(webSubs + extraSubs)
        }.build()

    val activity = context as? Activity
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(PLAYER_PREFS, Context.MODE_PRIVATE) }
    // Links from debrid services change every time, so resume by show + episode (or by title).
    val resumeKey = remember { if (animeId > 0 && episode > 0) "pos:$animeId:$episode" else "pos:title:${title.hashCode()}" }
    val tracksForEpisode = animeId > 0 && episode > 0
    val inPip by PipState.inPip

    var error by remember { mutableStateOf<String?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var markedWatched by remember { mutableStateOf(false) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    var fitButton by remember { mutableStateOf<android.widget.ImageButton?>(null) }
    // The bottom bar's clock: elapsed time, or time left ("-12:34") after a tap.
    var clockView by remember { mutableStateOf<android.widget.TextView?>(null) }
    var showRemaining by remember { mutableStateOf(false) }
    var subStyle by remember { mutableStateOf(SubtitleStyle.load(context)) }
    var showSubPanel by remember { mutableStateOf(false) }
    var fit by remember { mutableStateOf(Fit.FIT) }
    // On-screen feedback for gestures ("« 10s", "Brightness 60%", "Zoom"); the tick restarts its timer.
    var hud by remember { mutableStateOf<String?>(null) }
    var hudAlign by remember { mutableIntStateOf(0) }
    var hudTick by remember { mutableIntStateOf(0) }
    var casting by remember { mutableStateOf(false) }
    var skipTimes by remember { mutableStateOf<SkipTimes?>(null) }
    var seekMarks by remember { mutableStateOf<SeekBarMarks?>(null) }
    LaunchedEffect(seekMarks, skipTimes) { seekMarks?.times = skipTimes }
    LaunchedEffect(animeId, episode) {
        if (animeId > 0 && episode > 0) skipTimes = app.aniSkip.times(animeId, episode)
    }

    val player = remember {
        ExoPlayer.Builder(context).apply {
            // Site streams: send the Referer/Origin/cookies the site's player sent, or the video server refuses.
            web?.let { w ->
                val http = DefaultHttpDataSource.Factory()
                    .setUserAgent(w.headers["User-Agent"])
                    .setDefaultRequestProperties(w.headers - "User-Agent")
                    .setAllowCrossProtocolRedirects(true)
                setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
            }
        }.build().apply {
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
            setMediaItem(mediaItem())
            val saved = prefs.getLong(resumeKey, 0L)
            if (saved > 10_000L) seekTo(saved)
            prepare()
            playWhenReady = true
        }
    }

    fun updateClock() {
        val pos = player.currentPosition.coerceAtLeast(0)
        val dur = player.duration.takeIf { it > 0 }
        clockView?.text = if (showRemaining && dur != null) "-" + formatTime((dur - pos).coerceAtLeast(0)) else formatTime(pos)
    }
    LaunchedEffect(clockView, controlsVisible) {
        while (clockView != null && controlsVisible) { updateClock(); delay(250) }
    }

    // Screen lock: controls, gestures and back are off until the lock button is tapped again.
    var locked by remember { mutableStateOf(false) }
    var unlockShown by remember { mutableStateOf(false) }
    var seekTotal by remember { mutableStateOf(0L) }
    var seekSide by remember { mutableStateOf(0) }

    fun showHud(text: String, align: Int = 0) {
        hud = text
        hudAlign = align
        hudTick++
    }

    fun savePosition() {
        val pos = player.currentPosition
        val dur = player.duration
        // Nothing worth resuming at the very start, or in the last minute (ending, preview).
        if (pos < 10_000L || (dur > 0 && pos > dur - 60_000L)) prefs.edit().remove(resumeKey).apply()
        else prefs.edit().putLong(resumeKey, pos).apply()
    }

    // Next Episode: the same way this one is being watched. Debrid finds a cached source itself (or shows the
    // source list); a site stream opens the next episode's page, which hands its video straight back to this player.
    val totalEpisodes by androidx.compose.runtime.produceState<Int?>(null, animeId) {
        if (animeId > 0) value = app.library.observe(animeId).first()?.totalEpisodes?.takeIf { it > 0 }
            ?: runCatching { app.catalog.anime(animeId).episodes?.takeIf { it > 0 } }.getOrNull()
    }
    val nextEp = episode + 1
    val canNext = onNext != null && animeId > 0 && episode > 0 && totalEpisodes.let { it == null || episode < it }
    var findingNext by remember { mutableStateOf(false) }
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    var nextSources by remember { mutableStateOf(false) }
    var upNextClosed by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    val showTitle = title.substringBeforeLast(" · Episode ").ifBlank { title }

    fun playNext() {
        if (!canNext || findingNext) return
        countdown = null
        savePosition()
        findingNext = true
        scope.launch {
            if (web != null) {
                val page = app.nextEpisode.sitePage(animeId, web.pageUrl, nextEp)
                findingNext = false
                if (page == null) { showHud("Couldn't work out episode $nextEp's page"); return@launch }
                context.startActivity(com.ricky.kanbu.ui.browser.BrowserActivity.intent(context, page, animeId, autoPlay = true))
                onLeave()
            } else {
                runCatching { app.nextEpisode.debridUrl(animeId, nextEp) }
                    .onSuccess { link -> onNext?.invoke(link, "$showTitle · Episode $nextEp", nextEp) }
                    // Nothing plays straight away: let them pick a source for it instead.
                    .onFailure { showHud(it.message ?: "Couldn't find episode $nextEp"); player.pause(); nextSources = true }
                findingNext = false
            }
        }
    }

    // When an episode finishes, the next one starts after a short countdown (Cancel stops it).
    LaunchedEffect(ended, canNext) { if (ended && canNext && countdown == null && !upNextClosed) countdown = 5 }
    LaunchedEffect(countdown) {
        val c = countdown ?: return@LaunchedEffect
        if (c <= 0) playNext() else { delay(1000); if (countdown == c) countdown = c - 1 }
    }

    fun openExternally() {
        player.pause()
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*").putExtra("title", title)
        // MX Player and others read these; site streams need them to play at all.
        web?.headers?.let { h -> intent.putExtra("headers", h.flatMap { listOf(it.key, it.value) }.toTypedArray()) }
        // A downloaded episode is a file only Kanbu can read: Android won't hand a file:// link to another app.
        if (url.startsWith("file:")) {
            Toast.makeText(context, "Downloaded episodes play in Kanbu's player", Toast.LENGTH_SHORT).show()
            return
        }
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

    fun setFit(f: Fit) {
        fit = f
        playerView?.resizeMode = f.mode
        fitButton?.setImageResource(fitIcon(f))
        showHud(f.label)
    }

    fun loadSubtitle(link: String, result: SubtitleResult) {
        val name = (result.fileName ?: result.name).lowercase()
        val mime = when {
            name.endsWith(".ass") || name.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            name.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val sub = MediaItem.SubtitleConfiguration.Builder(Uri.parse(link))
            .setMimeType(mime).setLanguage(result.language).setLabel("OpenSubtitles").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        val pos = player.currentPosition
        player.setMediaItem(mediaItem(listOf(sub)), pos)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setPreferredTextLanguage(result.language).build()
        player.prepare()
        Toast.makeText(context, "Subtitles loaded", Toast.LENGTH_SHORT).show()
    }

    // Brightness (this window only) and media volume, for the swipe gestures.
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var dragLevel by remember { mutableStateOf(0f) }
    val gestures = remember {
        object : PlayerGestureListener {
            override fun onDoubleTap(side: Int) {
                if (locked) return
                seekBy(side * DOUBLE_TAP_SEEK_MS)
                // Taps in a row on the same side add up: "10s", "20s", "30s"… until the label fades.
                seekTotal = if (hud != null && seekSide == side) seekTotal + DOUBLE_TAP_SEEK_MS else DOUBLE_TAP_SEEK_MS
                seekSide = side
                val secs = seekTotal / 1000
                showHud(if (side < 0) "« ${secs}s" else "${secs}s »", side)
            }

            override fun onDragStart(target: DragTarget) {
                if (locked) return
                dragLevel = when (target) {
                    DragTarget.VOLUME -> audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                    DragTarget.BRIGHTNESS -> activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f }
                        ?: (runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128) / 255f)
                }
            }

            override fun onDrag(target: DragTarget, delta: Float) {
                if (locked) return
                dragLevel = (dragLevel + delta * 1.3f).coerceIn(0f, 1f)
                when (target) {
                    DragTarget.VOLUME -> {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(dragLevel * maxVolume), 0)
                        showHud("Volume ${(dragLevel * 100).toInt()}%", 1)
                    }
                    DragTarget.BRIGHTNESS -> activity?.window?.let { w ->
                        w.attributes = w.attributes.apply { screenBrightness = dragLevel.coerceAtLeast(0.01f) }
                        showHud("Brightness ${(dragLevel * 100).toInt()}%", -1)
                    }
                }
            }

            override fun onDragEnd() {}

            override fun onPinch(zoomIn: Boolean) { if (!locked) setFit(if (zoomIn) Fit.ZOOM else Fit.FIT) }
        }
    }

    LaunchedEffect(Unit) {
        val saved = prefs.getLong(resumeKey, 0L)
        if (saved > 10_000L) Toast.makeText(context, "Resuming at ${formatTime(saved)}", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(player) {
        var ticks = 0
        while (true) {
            delay(1000)
            position = player.currentPosition
            PipState.canEnter = player.isPlaying && error == null && !casting
            val dur = player.duration
            if (++ticks % 5 == 0 && player.isPlaying) savePosition()
            if (!markedWatched && tracksForEpisode && dur > 0 && position >= dur * WATCHED_FRACTION) {
                markedWatched = true
                scope.launch {
                    // Waits with the show's other unsaved changes for the anime page's Update button.
                    val pending = app.pendingEdits.get(animeId)
                    val entry = if (pending != null) pending.entry else app.library.observe(animeId).first()
                    // Only shows on your list, and only forward: rewatching an old episode changes nothing.
                    if (entry != null && entry.watched < episode) {
                        app.pendingEdits.set(animeId, com.ricky.kanbu.data.PendingEdits.Edit(app.library.withProgress(entry, episode)))
                        Toast.makeText(context, "Episode $episode watched · tap Update on the anime page to save", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    LaunchedEffect(locked) {
        playerView?.useController = !locked
        if (locked) playerView?.hideController()
        unlockShown = locked
    }
    LaunchedEffect(unlockShown) {
        if (unlockShown) { delay(2500); unlockShown = false }
    }
    // Locked, back only brings up the unlock button instead of leaving the video.
    BackHandler(enabled = locked) { unlockShown = true }

    LaunchedEffect(hudTick) {
        if (hudTick > 0) {
            delay(900)
            hud = null
            seekTotal = 0L
        }
    }

    // In PiP only the video shows; the controls come back with the full screen.
    LaunchedEffect(inPip) { playerView?.useController = !inPip }

    // Leaving the app without PiP, or closing the PiP window, pauses playback.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Chromecast: hand the stream to the TV and drive it with the same controls; take it back on disconnect.
    val castContext = remember { runCatching { CastContext.getSharedInstance(context) }.getOrNull() }
    val castPlayer = remember(castContext) { castContext?.let { runCatching { CastPlayer(it) }.getOrNull() } }
    DisposableEffect(castPlayer) {
        castPlayer?.setSessionAvailabilityListener(object : SessionAvailabilityListener {
            override fun onCastSessionAvailable() {
                if (web != null) {
                    // The TV fetches the video itself and can't send the site's Referer, so the server would refuse it.
                    Toast.makeText(context, "Videos from websites can't be cast", Toast.LENGTH_LONG).show()
                    return
                }
                if (url.startsWith("file:")) {
                    // The TV can't reach a file stored on the phone.
                    Toast.makeText(context, "Downloaded episodes can't be cast yet", Toast.LENGTH_LONG).show()
                    return
                }
                val pos = player.currentPosition
                player.pause()
                val item = MediaItem.Builder().setUri(url).setMimeType(guessVideoMime(url))
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build()).build()
                castPlayer.setMediaItem(item, pos)
                castPlayer.playWhenReady = true
                castPlayer.prepare()
                playerView?.player = castPlayer
                casting = true
            }

            override fun onCastSessionUnavailable() {
                val pos = castPlayer.currentPosition
                casting = false
                playerView?.player = player
                if (pos > 0) player.seekTo(pos)
                player.play()
            }
        })
        onDispose {
            castPlayer?.setSessionAvailabilityListener(null)
            castPlayer?.release()
        }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = "Can't play this file (${e.errorCodeName}). Its video or audio format may not be supported on this phone."
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) prefs.edit().remove(resumeKey).apply()
                ended = state == Player.STATE_ENDED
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
            PipState.canEnter = false
            if (player.playbackState != Player.STATE_ENDED) savePosition()
            player.removeListener(listener)
            player.release()
            window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insets?.show(WindowInsetsCompat.Type.navigationBars())
            activity?.requestedOrientation = oldOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                val view = PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    this.player = player
                    // Kanbu's own subtitles and fullscreen buttons go in the bottom bar instead (added below).
                    setShowSubtitleButton(false)
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> controlsVisible = v == android.view.View.VISIBLE })
                    // No dark tint over the whole picture while the controls show.
                    findViewById<android.view.View>(androidx.media3.ui.R.id.exo_controls_background)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    subtitleView?.let { subStyle.applyTo(it) }
                }
                playerView = view
                // Bottom bar, beside the settings button: subtitles (Kanbu's panel) and fullscreen (fit → zoom → stretch).
                view.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_basic_controls)?.let { bar ->
                    fun barButton(icon: Int, label: String, onClick: () -> Unit) = android.widget.ImageButton(ctx).apply {
                        setImageResource(icon)
                        contentDescription = label
                        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                        val pad = (12 * ctx.resources.displayMetrics.density).toInt()
                        setPadding(pad, pad, pad, pad)
                        val outValue = android.util.TypedValue()
                        ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)
                        setBackgroundResource(outValue.resourceId)
                        val size = (48 * ctx.resources.displayMetrics.density).toInt()
                        layoutParams = android.widget.LinearLayout.LayoutParams(size, size)
                        setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); onClick() }
                    }
                    bar.addView(barButton(androidx.media3.ui.R.drawable.exo_styled_controls_subtitle_on, "Subtitles") { showSubPanel = true }, 0)
                    fitButton = barButton(fitIcon(fit), "Fullscreen: fit, zoom or stretch") { setFit(Fit.entries[(fit.ordinal + 1) % Fit.entries.size]) }
                    bar.addView(fitButton, 1)
                }
                // Time: the elapsed clock on the left becomes Kanbu's own (tap it for time left), and the total moves right.
                val timeRow = view.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_time)
                val position = view.findViewById<android.widget.TextView>(androidx.media3.ui.R.id.exo_position)
                val total = view.findViewById<android.widget.TextView>(androidx.media3.ui.R.id.exo_duration)
                val rightBar = view.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_basic_controls)
                if (timeRow != null && position != null && total != null && rightBar != null) {
                    for (i in 0 until timeRow.childCount) timeRow.getChildAt(i).visibility = android.view.View.GONE
                    clockView = android.widget.TextView(ctx).apply {
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, position.textSize)
                        typeface = position.typeface
                        setTextColor(position.textColors)
                        includeFontPadding = false
                        val pad = (8 * ctx.resources.displayMetrics.density).toInt()
                        setPadding(pad, pad, pad, pad)
                        contentDescription = "Elapsed time; tap for time left"
                        setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); showRemaining = !showRemaining; updateClock() }
                    }
                    timeRow.addView(clockView, 0)
                    (total.parent as? ViewGroup)?.removeView(total)
                    total.visibility = android.view.View.VISIBLE
                    total.gravity = android.view.Gravity.CENTER_VERTICAL
                    total.setPadding(0, 0, (6 * ctx.resources.displayMetrics.density).toInt(), 0)
                    rightBar.addView(total, 0, android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                    ))
                    updateClock()
                }
                // The player's own buttons (play/pause, back/forward 10s, settings): a tick when tapped; their click still runs.
                listOf(
                    androidx.media3.ui.R.id.exo_play_pause, androidx.media3.ui.R.id.exo_rew, androidx.media3.ui.R.id.exo_ffwd,
                    androidx.media3.ui.R.id.exo_rew_with_amount, androidx.media3.ui.R.id.exo_ffwd_with_amount,
                    androidx.media3.ui.R.id.exo_settings, androidx.media3.ui.R.id.exo_prev, androidx.media3.ui.R.id.exo_next,
                ).forEach { id ->
                    view.findViewById<android.view.View>(id)?.setOnTouchListener { v, e ->
                        if (e.action == android.view.MotionEvent.ACTION_UP && v.isEnabled) v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        false
                    }
                }
                seekMarks = SeekBarMarks.attach(view, player)
                PlayerGestureFrame(ctx, gestures).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    addView(view)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (!inPip) {
            // Lock on the right edge, halfway down: shown with the controls; locked, a tap anywhere brings back the unlock.
            if (locked) {
                Box(
                    Modifier.fillMaxSize().clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                    ) { unlockShown = true },
                )
                if (unlockShown) LockButton(Icons.Filled.Lock, "Unlock screen", Modifier.align(Alignment.CenterEnd)) { locked = false }
            } else if (controlsVisible) {
                LockButton(Icons.Filled.LockOpen, "Lock screen", Modifier.align(Alignment.CenterEnd)) { locked = true }
            }

            hud?.let { text ->
                Box(Modifier.fillMaxSize().padding(horizontal = 48.dp), contentAlignment = when (hudAlign) {
                    -1 -> Alignment.CenterStart
                    1 -> Alignment.CenterEnd
                    else -> Alignment.Center
                }) {
                    Text(
                        text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0x99000000)).padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }

            if (casting) {
                Text(
                    "Playing on your TV", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(4.dp)).background(Color(0xCC000000)).padding(16.dp),
                )
            }

            // Title bar shows and hides with the player's controls.
            if (controlsVisible || error != null) {
                Row(Modifier.fillMaxWidth().background(Color(0x88000000)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { haptics.tick(); onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                    Text(
                        title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (canNext) IconButton(onClick = { haptics.confirm(); playNext() }, enabled = !findingNext) {
                        Icon(Icons.Filled.SkipNext, "Next episode", tint = Color.White)
                    }
                    IconButton(onClick = { haptics.tick(); (activity as? MainActivity)?.enterPip() }) {
                        Icon(Icons.Filled.PictureInPictureAlt, "Picture-in-picture", tint = Color.White)
                    }
                    if (castContext != null) {
                        AndroidView(
                            factory = { ctx -> MediaRouteButton(ctx).also { CastButtonFactory.setUpMediaRouteButton(ctx.applicationContext, it) } },
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    IconButton(onClick = { haptics.tick(); openExternally() }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in another app", tint = Color.White) }
                }
            }

            // Skip buttons only inside the opening/ending segments marked on the seek bar (AniSkip), gone once
            // the segment has passed. No marked segments, no button.
            val skip = skipTimes
            val skipButton: Pair<String, Long>? = when {
                error != null || casting -> null
                skip?.opening?.let { position in it } == true -> "Skip opening" to skip.opening!!.last
                skip?.ending?.let { position in it } == true -> "Skip ending" to skip.ending!!.last
                else -> null
            }
            skipButton?.let { (label, target) ->
                Button(
                    onClick = { haptics.tick(); player.seekTo(target.coerceAtMost(player.duration.takeIf { it > 0 } ?: target)) },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 96.dp),
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xCC000000), contentColor = Color.White),
                ) { Text(label, fontWeight = FontWeight.Bold) }
            }

            // Up next: during the ending, in the last 90 seconds, or once it's over (with the countdown).
            val dur = player.duration
            val inEnding = skip?.ending?.let { position in it } == true || (dur > 0 && dur - position < 90_000L)
            if (canNext && error == null && !casting && !upNextClosed && (ended || inEnding || findingNext)) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = if (skipButton != null) 152.dp else 96.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Color(0xCC000000)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { haptics.confirm(); playNext() }, enabled = !findingNext) {
                        Icon(Icons.Filled.SkipNext, null, tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                findingNext -> "Finding episode $nextEp…"
                                countdown != null -> "Episode $nextEp in ${countdown}s"
                                else -> "Next: Episode $nextEp"
                            },
                            color = Color.White, fontWeight = FontWeight.Bold,
                        )
                    }
                    if (!findingNext) IconButton(onClick = { haptics.tick(); countdown = null; upNextClosed = true }) {
                        Icon(Icons.Filled.Close, if (countdown != null) "Cancel" else "Hide", tint = Kanbu.TextDim)
                    }
                }
            }

            error?.let {
                Column(
                    Modifier.align(Alignment.Center).padding(32.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xCC000000)).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(it, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { haptics.tick(); openExternally() },
                        shape = RoundedCornerShape(4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Kanbu.Primary, contentColor = Color.White),
                    ) { Text("Open in VLC / MX Player", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    if (nextSources) {
        PlayEpisodeDialog(
            malId = animeId,
            showTitle = showTitle,
            startEpisode = nextEp,
            totalEpisodes = totalEpisodes,
            onPlay = { link, t, ep -> nextSources = false; onNext?.invoke(link, t, ep) },
            onSettings = { nextSources = false },
            onDismiss = { nextSources = false },
        )
    }

    if (showSubPanel) {
        SubtitlePanel(
            style = subStyle,
            onStyle = { s ->
                subStyle = s
                s.save(context)
                playerView?.subtitleView?.let { s.applyTo(it) }
            },
            defaultQuery = title.substringBefore(" · "),
            defaultEpisode = episode.takeIf { it > 0 },
            onLoad = { link, result -> showSubPanel = false; loadSubtitle(link, result) },
            onDismiss = { showSubPanel = false },
        )
    }
}

/** Size, colour, background and position of subtitles, plus searching OpenSubtitles. */
@Composable
private fun SubtitlePanel(
    style: SubtitleStyle,
    onStyle: (SubtitleStyle) -> Unit,
    defaultQuery: String,
    defaultEpisode: Int?,
    onLoad: (link: String, result: SubtitleResult) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf(defaultQuery) }
    var episodeText by remember { mutableStateOf(defaultEpisode?.toString().orEmpty()) }
    var language by remember { mutableStateOf("en") }
    var results by remember { mutableStateOf<List<SubtitleResult>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 64.dp, vertical = 16.dp).fillMaxWidth().fillMaxHeight()
                .clip(RoundedCornerShape(4.dp)).background(Kanbu.Background),
        ) {
            Row(Modifier.fillMaxWidth().background(Kanbu.Card).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("Style", "OpenSubtitles").forEachIndexed { i, label ->
                    TextButton(onClick = { tab = i }) {
                        Text(label, color = if (tab == i) Kanbu.Accent else Kanbu.TextDim, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Close", color = Kanbu.TextDim) }
            }
            if (tab == 0) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChoiceRow("Size", SubSize.entries, style.size, { it.label }) { onStyle(style.copy(size = it)) }
                    ColorRow(style.color) { onStyle(style.copy(color = it)) }
                    ChoiceRow("Background", SubBackground.entries, style.background, { it.label }) { onStyle(style.copy(background = it)) }
                    ChoiceRow("Position", SubPosition.entries, style.position, { it.label }) { onStyle(style.copy(position = it)) }
                    Text("Applies to every video, over the file's own subtitle styling. Pick tracks with the CC button.", color = Kanbu.TextDim, fontSize = 13.sp)
                }
            } else {
                Column(Modifier.padding(16.dp)) {
                    if (!app.openSubtitles.isConfigured) {
                        Text("Add your OpenSubtitles API key in Settings → Debrid services to search for subtitles.", color = Color.White, fontSize = 15.sp)
                        return@Column
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(query, { query = it }, label = { Text("Show") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(episodeText, { episodeText = it.filter(Char::isDigit) }, label = { Text("Ep") }, singleLine = true, modifier = Modifier.width(80.dp))
                        OutlinedTextField(language, { language = it.take(5) }, label = { Text("Lang") }, singleLine = true, modifier = Modifier.width(80.dp))
                        Button(
                            enabled = query.isNotBlank() && !busy,
                            onClick = {
                                busy = true
                                message = null
                                scope.launch {
                                    runCatching { app.openSubtitles.search(query.trim(), episodeText.toIntOrNull(), language.ifBlank { "en" }) }
                                        .onSuccess { results = it; if (it.isEmpty()) message = "No subtitles found. Try the English title, or another language." }
                                        .onFailure { message = it.message }
                                    busy = false
                                }
                            },
                            shape = RoundedCornerShape(4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Kanbu.Primary, contentColor = Color.White),
                        ) { Text("Search") }
                    }
                    Spacer(Modifier.height(8.dp))
                    message?.let { Text(it, color = Kanbu.Reddish, fontSize = 14.sp) }
                    if (busy) CircularProgressIndicator(color = Kanbu.Accent, modifier = Modifier.padding(8.dp))
                    LazyColumn(Modifier.heightIn(max = 600.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(results.orEmpty(), key = { it.fileId }) { r ->
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(enabled = !busy) {
                                    busy = true
                                    message = null
                                    scope.launch {
                                        runCatching { app.openSubtitles.downloadLink(r.fileId) }
                                            .onSuccess { link -> onLoad(link, r) }
                                            .onFailure { message = it.message }
                                        busy = false
                                    }
                                }.padding(10.dp),
                            ) {
                                Text(r.name, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(r.language.uppercase(), "${r.downloads} downloads", "Hearing impaired".takeIf { r.hearingImpaired }).joinToString(" · "),
                                    color = Kanbu.TextDim, fontSize = 12.sp,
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
private fun <T> ChoiceRow(label: String, options: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(110.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o -> OutlineChip(name(o), { onPick(o) }, selected = o == selected, small = true) }
        }
    }
}

/** Subtitle colours as round swatches; the picked one gets an accent ring. */
@Composable
private fun ColorRow(selected: SubColor, onPick: (SubColor) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Colour", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(110.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SubColor.entries.forEach { c ->
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .border(3.dp, if (c == selected) Kanbu.Accent else Color.Transparent, CircleShape)
                        .padding(5.dp).clip(CircleShape).background(Color(c.argb))
                        .clickable { onPick(c) },
                )
            }
        }
    }
}

private fun guessVideoMime(url: String): String {
    val path = Uri.parse(url).lastPathSegment.orEmpty().lowercase()
    return when {
        path.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
        path.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
        else -> MimeTypes.VIDEO_MP4
    }
}

/** 754000 -> "12:34", 3754000 -> "1:02:34" */
private fun formatTime(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
