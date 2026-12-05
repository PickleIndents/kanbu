package com.ricky.kanbu.data

/** One opening or ending theme, as MyAnimeList lists it ("#1: "Tank!" by The Seatbelts (eps 1-25)"). */
data class Song(val opening: Boolean, val text: String) {
    /** "Tank!" by The Seatbelts — without the "#1:" number and the "(eps 1-25)" range. */
    val cleanText: String
        get() = text.replace(Regex("^#?\\d+:\\s*"), "").replace(Regex("\\s*\\((eps?|episodes?)\\b[^)]*\\)\\s*$", RegexOption.IGNORE_CASE), "").trim()

    /** "eps 1-25", when MAL gives the episode range. */
    val episodes: String?
        get() = Regex("\\((eps?\\s[^)]*)\\)\\s*$").find(text)?.groupValues?.get(1)
}

/** A MyAnimeList news article about a show. */
data class NewsItem(val title: String, val url: String, val image: String?, val excerpt: String, val date: String)

/** A trailer or an episode on a streaming site. */
data class VideoItem(val title: String, val thumbnail: String?, val url: String, val site: String, val trailer: Boolean = false)
