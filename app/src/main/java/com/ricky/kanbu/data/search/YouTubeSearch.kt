package com.ricky.kanbu.data.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Finds the top YouTube result for a search (no API key: reads the video IDs out of the results page),
 * so theme songs and soundtracks can open the video itself, with its thumbnail, instead of a search.
 */
class YouTubeSearch(private val http: OkHttpClient) {
    suspend fun firstVideo(query: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://www.youtube.com/results?search_query=" + android.net.Uri.encode(query)
            val request = Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36")
                .header("Accept-Language", "en")
                .build()
            http.newCall(request).execute().use { r ->
                if (!r.isSuccessful) return@use null
                VIDEO_ID.find(r.body?.string().orEmpty())?.groupValues?.get(1)
            }
        }.getOrNull()
    }

    private companion object {
        /** The first plain video in the results (skips channels, playlists and shorts shelves). */
        val VIDEO_ID = Regex(""""videoRenderer":\{"videoId":"([A-Za-z0-9_-]{11})"""")
    }
}
