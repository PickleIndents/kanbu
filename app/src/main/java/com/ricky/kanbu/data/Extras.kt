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
data class VideoItem(val title: String, val thumbnail: String?, val url: String, val site: String, val trailer: Boolean = false)
