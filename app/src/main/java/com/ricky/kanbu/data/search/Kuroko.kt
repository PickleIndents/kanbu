package com.ricky.kanbu.data.search

import com.ricky.kanbu.data.jikan.Anime

/**
 * Links straight to a show's episode on kuroko.cc. Its pages are keyed by AniList ID
 * ("/watch?id=<anilistId>&ep=<n>"), so this reuses AniStream's remembered MAL-to-AniList lookup.
 */
class Kuroko(private val aniStream: AniStream) {
    /** The episode page (or the show page when [episode] is unknown); null when AniList has no match. */
    suspend fun pageFor(anime: Anime, episode: Int?): String? {
        val id = aniStream.anilistId(anime.malId) ?: return null
        return if (episode != null && episode > 0) "$BASE/watch?id=$id&ep=$episode" else "$BASE/details?id=$id"
    }

    companion object {
        const val BASE = "https://kuroko.cc"
    }
}
