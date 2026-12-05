package com.ricky.kanbu.data.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** Where an episode's opening and ending are, in milliseconds. Either may be unknown. */
data class SkipTimes(val opening: LongRange?, val ending: LongRange?)

@Serializable private data class SkipInterval(val startTime: Double = 0.0, val endTime: Double = 0.0)
@Serializable private data class SkipResult(val interval: SkipInterval = SkipInterval(), val skipType: String = "")
@Serializable private data class SkipResponse(val found: Boolean = false, val results: List<SkipResult> = emptyList())

/**
 * AniSkip (aniskip.com): community-submitted opening and ending times for anime episodes,
 * looked up by MyAnimeList id and episode number. Free, no key. The times come from whichever
 * release the submitter watched, so a release with extra footage can be off by a few seconds.
 */
class AniSkip(private val http: OkHttpClient, private val json: Json) {
    /** The episode's opening/ending, or null when AniSkip has nothing for it (or can't be reached). */
    suspend fun times(malId: Int, episode: Int): SkipTimes? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.aniskip.com/v2/skip-times/$malId/$episode?types=op&types=ed&episodeLength=0"
            http.newCall(Request.Builder().url(url).build()).execute().use { res ->
                // 404 means "no skip times found" for this episode.
                if (!res.isSuccessful) return@runCatching null
                val r = json.decodeFromString<SkipResponse>(res.body?.string().orEmpty())
                if (!r.found) return@runCatching null
                fun range(type: String) = r.results.firstOrNull { it.skipType == type }?.interval
                    ?.takeIf { it.endTime > it.startTime }
                    ?.let { (it.startTime * 1000).toLong()..(it.endTime * 1000).toLong() }
                SkipTimes(range("op"), range("ed")).takeIf { it.opening != null || it.ending != null }
            }
        }.getOrNull()
    }
}
