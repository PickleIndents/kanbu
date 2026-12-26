package com.ricky.kanbu.ui.screens

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.ricky.kanbu.AppContainer
import com.ricky.kanbu.data.PrefetchNext
import com.ricky.kanbu.ui.browser.PagePrefetch
import com.ricky.kanbu.ui.browser.WebStream
import com.ricky.kanbu.ui.browser.WebStreams
import kotlinx.coroutines.CancellationException

/** Subtitles the site's page loaded, for the player's track list. */
internal fun webSubtitles(web: WebStream?): List<MediaItem.SubtitleConfiguration> =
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

internal fun episodeMediaItem(url: String, web: WebStream?, extraSubs: List<MediaItem.SubtitleConfiguration> = emptyList()): MediaItem =
    MediaItem.Builder().setUri(url).apply {
        if (web?.hls == true) setMimeType(MimeTypes.APPLICATION_M3U8)
        setSubtitleConfigurations(webSubtitles(web) + extraSubs)
    }.build()

/** Links from debrid services change every time, so resume by show + episode (or by title). */
internal fun resumeKey(animeId: Int, episode: Int, title: String): String =
    if (animeId > 0 && episode > 0) "pos:$animeId:$episode" else "pos:title:${title.hashCode()}"

/** The episode's length, kept beside its resume position for the Episodes tab's progress bars. */
internal fun lengthKey(animeId: Int, episode: Int): String = "len:$animeId:$episode"

/** A player loading [url] from [startAt], paused until told to play. */
@OptIn(UnstableApi::class)
internal fun episodePlayer(context: Context, url: String, web: WebStream?, dub: Boolean, startAt: Long, loadControl: LoadControl? = null): ExoPlayer =
    ExoPlayer.Builder(context).apply {
        // Site streams: send the Referer/Origin/cookies the site's player sent, or the video server refuses.
        web?.let { w ->
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(w.headers["User-Agent"])
                .setDefaultRequestProperties(w.headers - "User-Agent")
                .setAllowCrossProtocolRedirects(true)
            setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
        }
        loadControl?.let { setLoadControl(it) }
    }.build().apply {
        trackSelectionParameters = trackSelectionParameters.buildUpon().apply {
            if (dub) {
                setPreferredAudioLanguages("en", "eng")
            } else {
                setPreferredAudioLanguages("ja", "jpn")
                setPreferredTextLanguages("en", "eng")
                setSelectUndeterminedTextLanguage(true)
            }
        }.build()
        setMediaItem(episodeMediaItem(url, web))
        if (startAt > 10_000L) seekTo(startAt)
        prepare()
    }

/** Loads only the start of the episode while it waits its turn, then behaves like any other player's. */
@OptIn(UnstableApi::class)
private class WaitingLoadControl : DefaultLoadControl() {
    @Volatile var waiting = true

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (waiting && (parameters.bufferedDurationUs >= MAX_WAITING_US || allocator.totalBytesAllocated >= MAX_WAITING_BYTES)) return false
        return super.shouldContinueLoading(parameters)
    }

    private companion object {
        const val MAX_WAITING_US = 30_000_000L
        /** Two players share the app's memory, so a very high bitrate file gets fewer seconds. */
        const val MAX_WAITING_BYTES = 24 * 1024 * 1024
    }
}

/**
 * The next episode, found and partly loaded while this one is still playing. Its player is handed over as it is when the
 * episode changes, so it starts straight away.
 */
@OptIn(UnstableApi::class)
internal class NextUp private constructor(
    val url: String,
    /** A [WebStreams] id for a site's video; empty for debrid. */
    val webStream: String,
    private val episode: Int,
    private val player: ExoPlayer,
    private val loadControl: WaitingLoadControl,
) {
    private val madeAt = SystemClock.elapsedRealtime()

    /** Links expire, so one made before a long pause is found again. */
    val usable: Boolean get() = player.playerError == null && SystemClock.elapsedRealtime() - madeAt < MAX_AGE_MS

    fun release() = player.release()

    companion object {
        private const val MAX_AGE_MS = 30 * 60_000L
        private var handedOver: NextUp? = null

        fun handOver(next: NextUp) {
            handedOver?.release()
            handedOver = next
        }

        /** The waiting player for this video, now the caller's to play and release. */
        fun take(url: String, episode: Int): ExoPlayer? {
            val next = handedOver ?: return null
            handedOver = null
            if (next.url != url || next.episode != episode) { next.release(); return null }
            next.loadControl.waiting = false
            return next.player
        }

        fun allowed(context: Context, app: AppContainer): Boolean {
            if ((context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice) return false
            return when (app.settings.prefetchNext.value) {
                PrefetchNext.ON -> true
                PrefetchNext.WIFI -> !(context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
                PrefetchNext.OFF -> false
            }
        }

        /** Null when it can't be had without asking; Next Episode then finds it the usual way. Call on the main thread. */
        suspend fun prepare(activity: Activity, app: AppContainer, animeId: Int, episode: Int, from: WebStream?, asked: Boolean = false): NextUp? {
            var web: WebStream? = null
            val url = try {
                if (from == null) app.nextEpisode.debridUrl(animeId, episode, onlyCached = true)
                else {
                    val page = app.nextEpisode.sitePage(animeId, from.pageUrl, episode) ?: return null
                    web = PagePrefetch.catchEpisode(activity, page, episode, asked) ?: return null
                    web.url
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return null
            }
            val control = WaitingLoadControl()
            val startAt = activity.getSharedPreferences(PLAYER_PREFS, Context.MODE_PRIVATE).getLong(resumeKey(animeId, episode, ""), 0L)
            val dub = app.episodes.audio == com.ricky.kanbu.data.search.AudioChoice.DUB
            val player = episodePlayer(activity, url, web, dub, startAt, control)
            return NextUp(url, web?.let(WebStreams::put).orEmpty(), episode, player, control)
        }
    }
}
