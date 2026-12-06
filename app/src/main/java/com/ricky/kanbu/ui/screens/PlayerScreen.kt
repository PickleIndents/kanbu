package com.ricky.kanbu.ui.screens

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

/** AniSkip fallback: openings run ~1:30 with the title card, so 85 s skips the song; cold opens need the 6-minute window. */
private const val INTRO_SKIP_MS = 85_000L
private const val INTRO_WINDOW_MS = 6 * 60_000L
private const val DOUBLE_TAP_SEEK_MS = 10_000L
/** How far through an episode counts as watched (the rest is usually the ending and preview). */
private const val WATCHED_FRACTION = 0.85
private const val PLAYER_PREFS = "kanbu_player"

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
fun PlayerScreen(url: String, title: String, animeId: Int = 0, episode: Int = 0, webStream: String = "", onBack: () -> Unit) {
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

    fun openExternally() {
        player.pause()
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*").putExtra("title", title)
        // MX Player and others read these; site streams need them to play at all.
        web?.headers?.let { h -> intent.putExtra("headers", h.flatMap { listOf(it.key, it.value) }.toTypedArray()) }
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
                seekBy(side * DOUBLE_TAP_SEEK_MS)
                showHud(if (side < 0) "« 10s" else "10s »", side)
            }

            override fun onDragStart(target: DragTarget) {
                dragLevel = when (target) {
                    DragTarget.VOLUME -> audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                    DragTarget.BRIGHTNESS -> activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f }
                        ?: (runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128) / 255f)
                }
            }

            override fun onDrag(target: DragTarget, delta: Float) {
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

            override fun onPinch(zoomIn: Boolean) = setFit(if (zoomIn) Fit.ZOOM else Fit.FIT)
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

    LaunchedEffect(hudTick) {
        if (hudTick > 0) {
            delay(900)
            hud = null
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
                    setShowSubtitleButton(true)
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> controlsVisible = v == android.view.View.VISIBLE })
                    subtitleView?.let { subStyle.applyTo(it) }
                }
                playerView = view
                seekMarks = SeekBarMarks.attach(view, player)
                PlayerGestureFrame(ctx, gestures).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    addView(view)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (!inPip) {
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
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                    Text(
                        title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { showSubPanel = true }) { Icon(Icons.Filled.Subtitles, "Subtitles", tint = Color.White) }
                    IconButton(onClick = { setFit(Fit.entries[(fit.ordinal + 1) % Fit.entries.size]) }) {
                        Icon(Icons.Filled.AspectRatio, "Fit, zoom or stretch", tint = Color.White)
                    }
                    IconButton(onClick = { (activity as? MainActivity)?.enterPip() }) {
                        Icon(Icons.Filled.PictureInPictureAlt, "Picture-in-picture", tint = Color.White)
                    }
                    if (castContext != null) {
                        AndroidView(
                            factory = { ctx -> MediaRouteButton(ctx).also { CastButtonFactory.setUpMediaRouteButton(ctx.applicationContext, it) } },
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    IconButton(onClick = ::openExternally) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in another app", tint = Color.White) }
                }
            }

            // Skip buttons. With AniSkip times: "Skip opening"/"Skip ending" only while those play,
            // controls up or not. Without: "Skip intro +1:25" while the controls are up, early on.
            val skip = skipTimes
            val skipButton: Pair<String, Long>? = when {
                error != null || casting -> null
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
