package com.ricky.kanbu.data.search

import android.content.Context
import android.net.Uri
import androidx.core.text.HtmlCompat
import com.ricky.kanbu.data.jikan.Anime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Finds a show's page on animepahe.ch through the site's WordPress search API, so the More tab
 * opens the show (or its next episode) instead of a search page. Matches are remembered per show.
 */
class AnimePahe(context: Context, private val http: OkHttpClient, private val json: Json) {
    @Serializable private data class Hit(val title: String = "", val url: String = "", val subtype: String = "")

    private val prefs = context.getSharedPreferences("animepahe_matches", Context.MODE_PRIVATE)

    /** The episode page if it exists, else the series page; null when no result matches the show well enough. */
    suspend fun pageFor(anime: Anime, episode: Int?): String? = withContext(Dispatchers.IO) {
        val series = seriesUrl(anime) ?: return@withContext null
        val slug = series.trimEnd('/').substringAfterLast('/')
        episode?.takeIf { it > 0 }
            ?.let { "$BASE/$slug-episode-$it-english-subbed/" }
            ?.takeIf { exists(it) }
            ?: series
    }

    private fun seriesUrl(anime: Anime): String? {
        val key = anime.malId.toString()
        prefs.getString(key, null)?.let { return it }
        val names = (listOfNotNull(anime.title, anime.titleEnglish) + anime.synonyms)
            .map(::normalize).filter { it.isNotBlank() }.distinct()
        if (names.isEmpty()) return null
        val queries = listOfNotNull(anime.title, anime.titleEnglish).filter { it.isNotBlank() }.distinct()
        for (q in queries) {
            val best = search(q)
                .map { it to score(it.title, names) }
                .filter { it.second >= MIN_SCORE }
                .maxByOrNull { it.second }
                ?.first ?: continue
            prefs.edit().putString(key, best.url).apply()
            return best.url
        }
        return null
    }

    private fun search(query: String): List<Hit> = runCatching {
        val url = "$BASE/wp-json/wp/v2/search?per_page=20&search=" + Uri.encode(query)
        http.newCall(Request.Builder().url(url).build()).execute().use { res ->
            if (!res.isSuccessful) return@use emptyList()
            json.decodeFromString<List<Hit>>(res.body?.string().orEmpty())
                .filter { it.subtype == "series" && it.url.startsWith("$BASE/series/") }
        }
    }.getOrDefault(emptyList())

    /** For the existence check only: AnimePahe can take seconds to answer, and the browser shouldn't wait on it. */
    private val quick = http.newBuilder().callTimeout(1500, java.util.concurrent.TimeUnit.MILLISECONDS).build()

    /**
     * Whether the episode page is there. Only a definite "not found" falls back to the series page; a slow or failed
     * check counts as there, so the tap opens the episode straight away instead of waiting.
     */
    private fun exists(url: String): Boolean = runCatching {
        quick.newCall(Request.Builder().url(url).head().build()).execute().use { it.code != 404 && it.code != 410 }
    }.getOrDefault(true)

    companion object {
        private const val BASE = "https://animepahe.ch"
        private const val MIN_SCORE = 0.8

        private val DUB = Regex("""\(\s*dub\s*\)""", RegexOption.IGNORE_CASE)

        fun normalize(s: String): String =
            HtmlCompat.fromHtml(s, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
                .lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

        private val SEASON = Regex("""\b(?:season\s*(\d+)|(\d+)(?:st|nd|rd|th)\s+season)\b""")
        private val PART = Regex("""\bpart\s*(\d+)\b""")

        private data class Parsed(val season: Int, val part: Int, val words: Set<String>)

        /** Season and part default to 1 so "Show" and "Show Season 2" never match each other. */
        private fun parse(normalized: String): Parsed {
            val season = SEASON.find(normalized)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toInt() ?: 1
            val part = PART.find(normalized)?.groupValues?.get(1)?.toInt() ?: 1
            val words = normalized.replace(SEASON, " ").replace(PART, " ").split(' ').filter { it.isNotBlank() }.toSet()
            return Parsed(season, part, words)
        }

        /** 1.0 for the same words, else word overlap (Dice); a different season or part scores 0; dubs rank just below subs. */
        fun score(resultTitle: String, names: List<String>): Double {
            val dub = DUB.containsMatchIn(resultTitle)
            val r = parse(normalize(DUB.replace(resultTitle, "")))
            val best = names.maxOf { name ->
                val n = parse(name)
                when {
                    n.season != r.season || n.part != r.part -> 0.0
                    n.words.isEmpty() || r.words.isEmpty() -> 0.0
                    else -> 2.0 * (n.words intersect r.words).size / (n.words.size + r.words.size)
                }
            }
            return if (dub) best - 0.05 else best
        }
    }
}
