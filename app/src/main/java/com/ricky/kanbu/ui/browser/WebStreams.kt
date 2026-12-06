package com.ricky.kanbu.ui.browser

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * A video stream caught from a web page in the in-app browser, with the headers its server checks
 * (Referer, Origin, User-Agent, cookies), so Kanbu's own player can play it.
 */
data class WebStream(
    val url: String,
    val headers: Map<String, String>,
    val subtitles: List<WebSubtitle>,
    /** The page it came from; the browser reopens there when the player closes. */
    val pageUrl: String,
    val title: String,
    val hls: Boolean,
)

data class WebSubtitle(val url: String, val label: String)

/** Hands a [WebStream] from the browser to the player route; only ids go through navigation. */
object WebStreams {
    const val EXTRA_ID = "web_stream"
    const val EXTRA_ANIME = "web_stream_anime"
    const val EXTRA_EPISODE = "web_stream_episode"

    private val streams = ConcurrentHashMap<String, WebStream>()

    fun put(stream: WebStream): String = UUID.randomUUID().toString().also { streams[it] = stream }

    fun get(id: String): WebStream? = if (id.isEmpty()) null else streams[id]
}
