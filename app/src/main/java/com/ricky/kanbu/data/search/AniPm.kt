package com.ricky.kanbu.data.search

import com.ricky.kanbu.data.jikan.Anime

/**
 * Links straight to a show's episode on anipm.pk. The site numbers shows its own way, but "/ani/<anilistId>?ep=<n>"
 * redirects to the show with that episode, so this reuses AniStream's remembered MAL-to-AniList lookup.
 */
class AniPm(private val aniStream: AniStream) {
    /** The episode page (or the show page when [episode] is unknown); null when AniList has no match. */
    suspend fun pageFor(anime: Anime, episode: Int?): String? {
        val id = aniStream.anilistId(anime.malId) ?: return null
        return if (episode != null && episode > 0) "$BASE/ani/$id?ep=$episode" else "$BASE/ani/$id"
    }

    companion object {
        const val BASE = "https://anipm.pk"
    }
}
