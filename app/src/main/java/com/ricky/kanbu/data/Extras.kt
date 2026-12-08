package com.ricky.kanbu.data

import kotlinx.serialization.Serializable

/** As MAL lists it: "#1: "Tank!" by The Seatbelts (eps 1-25)". */
@Serializable
data class Song(val opening: Boolean, val text: String) {
    /** Without the "#1:" number and the "(eps 1-25)" range. */
    val cleanText: String
        get() = text.replace(Regex("^#?\\d+:\\s*"), "").replace(Regex("\\s*\\((eps?|episodes?)\\b[^)]*\\)\\s*$", RegexOption.IGNORE_CASE), "").trim()

    val episodes: String?
        get() = Regex("\\((eps?\\s[^)]*)\\)\\s*$").find(text)?.groupValues?.get(1)
}

@Serializable
data class NewsItem(val title: String, val url: String, val image: String?, val excerpt: String, val date: String)

@Serializable
data class VideoItem(val title: String, val thumbnail: String?, val url: String, val site: String, val trailer: Boolean = false, val kind: String = "") {
    companion object {
        /** A promo video (PV, trailer, announcement) from MAL's list, via Jikan. */
        const val PROMO = "promo"
        /** An opening/ending music video (MAL's list, via Jikan). */
        const val MUSIC = "music"
        /** A YouTube search for a theme song with no music video listed. */
        const val SONG_SEARCH = "song"
        /** A YouTube search for the show's soundtrack. */
        const val OST = "ost"
    }
}

/** The video ID of a YouTube watch, short or embed link; null for anything else. */
fun youtubeId(url: String): String? =
    Regex("""(?:youtube(?:-nocookie)?\.com/(?:watch\?v=|embed/|shorts/)|youtu\.be/)([A-Za-z0-9_-]{11})""").find(url)?.groupValues?.get(1)

/** YouTube's own thumbnail for a video: always there, unlike the ones the anime sites list. */
fun youtubeThumbnail(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
