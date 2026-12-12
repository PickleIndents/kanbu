package com.ricky.kanbu.data.search

import android.content.Context
import android.net.Uri
import com.ricky.kanbu.data.jikan.Anime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Finds a show's page on animesuge.cz. The site's search ("/filter?keyword=") gives candidate shows; each show's
 * episode list carries the MAL ID ("data-mal"), so a candidate is only taken when it is the same show. Episode pages
 * are "/anime/<slug>/ep-<n>". Matches are remembered per show.
 */
class AnimeSuge(context: Context, private val http: OkHttpClient, private val json: Json) {
    private data class Hit(val slug: String, val title: String, val romaji: String)

    private val prefs = context.getSharedPreferences("animesuge_matches", Context.MODE_PRIVATE)

    /** The episode page (or the show page when [episode] is unknown); null when no result is the show. */
    suspend fun pageFor(anime: Anime, episode: Int?): String? = withContext(Dispatchers.IO) {
        val slug = slugFor(anime) ?: return@withContext null
        if (episode != null && episode > 0) "$BASE/anime/$slug/ep-$episode" else "$BASE/anime/$slug"
    }

    private fun slugFor(anime: Anime): String? {
        val key = anime.malId.toString()
        prefs.getString(key, null)?.let { return it }
        val names = (listOfNotNull(anime.title, anime.titleEnglish) + anime.synonyms)
            .map(AnimePahe::normalize).filter { it.isNotBlank() }.distinct()
        if (names.isEmpty()) return null
        val queries = listOfNotNull(anime.title, anime.titleEnglish).filter { it.isNotBlank() }.distinct()
        val tried = mutableSetOf<String>()
        // A show whose episodes carry no MAL ID can still be taken on a near-exact title.
        var unverified: String? = null
        for (q in queries) {
            val ranked = search(q)
                .filter { tried.add(it.slug) }
                .map { it to maxOf(AnimePahe.score(it.title, names), AnimePahe.score(it.romaji, names)) }
                .filter { it.second >= MIN_SCORE }
                .sortedByDescending { it.second }
                .take(MAX_CHECKS)
            for ((hit, score) in ranked) {
                when (val mal = malIdOf(hit.slug)) {
                    anime.malId -> return hit.slug.also { prefs.edit().putString(key, it).apply() }
                    0 -> if (unverified == null && score >= TRUSTED_SCORE) unverified = hit.slug
                    else -> Unit // another show, or the check failed
                }
            }
        }
        return unverified?.also { prefs.edit().putString(key, it).apply() }
    }

    private fun search(query: String): List<Hit> = runCatching {
        get("$BASE/filter?keyword=" + Uri.encode(query))?.let { html ->
            // Each result: <div class="name"><a href=".../anime/<slug>/ep-<n>" data-jp="<romaji>">English title</a>
            CARD.findAll(html).mapNotNull { m ->
                val attrs = m.groupValues[1]
                val slug = SLUG.find(attrs)?.groupValues?.get(1) ?: return@mapNotNull null
                val title = m.groupValues[2].trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                Hit(slug, title, ROMAJI.find(attrs)?.groupValues?.get(1).orEmpty())
            }.distinctBy { it.slug }.toList()
        }.orEmpty()
    }.getOrDefault(emptyList())

    /** The MAL ID on the show's episodes; 0 when they carry none; null when the pages couldn't be read. */
    private fun malIdOf(slug: String): Int? = runCatching {
        val page = get("$BASE/anime/$slug") ?: return null
        val id = SHOW_ID.find(page)?.groupValues?.get(1) ?: return null
        val body = get("$BASE/ajax/episode/list/$id", ajax = true) ?: return null
        val list = json.parseToJsonElement(body).jsonObject["result"]?.jsonPrimitive?.content ?: return null
        EPISODE_MAL.find(list)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }.getOrNull()

    private fun get(url: String, ajax: Boolean = false): String? {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT)
            .apply { if (ajax) header("X-Requested-With", "XMLHttpRequest").header("Referer", "$BASE/") }
            .build()
        return http.newCall(request).execute().use { if (it.isSuccessful) it.body?.string() else null }
    }

    companion object {
        const val BASE = "https://animesuge.cz"
        /** Candidates are checked against the MAL ID, so the title only has to be close. */
        private const val MIN_SCORE = 0.5
        private const val TRUSTED_SCORE = 0.9
        private const val MAX_CHECKS = 4
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

        private val CARD = Regex("""<div class="name">\s*<a\s([^>]*)>([^<]*)</a>""")
        private val SLUG = Regex("""href="[^"]*/anime/([a-z0-9-]+)/ep-\d+"""")
        private val ROMAJI = Regex("""data-jp="([^"]*)"""")
        private val SHOW_ID = Regex("""data-id="(\d+)"""")
        private val EPISODE_MAL = Regex("""data-mal="(\d+)"""")
    }
}
