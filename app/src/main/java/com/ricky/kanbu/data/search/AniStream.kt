package com.ricky.kanbu.data.search

import android.content.Context
import com.ricky.kanbu.data.anilist.AniListApi
import com.ricky.kanbu.data.jikan.Anime

/**
 * Links straight to a show's episode on anistream.one. Its pages are keyed by AniList ID
 * ("/watch/<title>-<anilistId>-episode-<n>"; the title part is only for looks), so this only
 * needs the AniList ID for the show's MAL ID, which is remembered per show.
 */
class AniStream(context: Context, private val anilist: AniListApi) {
    private val prefs = context.getSharedPreferences("anistream_ids", Context.MODE_PRIVATE)

    /** The episode page (or the show page when [episode] is unknown); null when AniList has no match. */
    suspend fun pageFor(anime: Anime, episode: Int?): String? {
        val id = anilistId(anime.malId) ?: return null
        val slug = slugify(anime.titleEnglish?.takeIf { it.isNotBlank() } ?: anime.title).ifEmpty { "anime" } + "-$id"
        return if (episode != null && episode > 0) "$BASE/watch/$slug-episode-$episode" else "$BASE/anime/$slug"
    }

    /** The AniList ID for [malId], remembered per show; also used by [AniXo]. */
    suspend fun anilistId(malId: Int): Int? {
        val key = malId.toString()
        prefs.getInt(key, 0).takeIf { it > 0 }?.let { return it }
        val id = runCatching { anilist.idsForMal(listOf(malId))[malId] }.getOrNull() ?: return null
        prefs.edit().putInt(key, id).apply()
        return id
    }

    companion object {
        const val BASE = "https://anistream.one"

        fun slugify(title: String): String =
            title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }
}
