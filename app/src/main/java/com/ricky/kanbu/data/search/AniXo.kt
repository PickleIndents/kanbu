package com.ricky.kanbu.data.search

import com.ricky.kanbu.data.jikan.Anime

/**
 * Links straight to a show's episode on anixo.live. Its pages are keyed by AniList ID
 * ("/watch/<anilistId>/<slug>?ep=<n>"; the slug is only for looks), so this reuses AniStream's
 * remembered MAL-to-AniList lookup.
 */
class AniXo(private val aniStream: AniStream) {
    /** The episode page (or the show page when [episode] is unknown); null when AniList has no match. */
    suspend fun pageFor(anime: Anime, episode: Int?): String? {
        val id = aniStream.anilistId(anime.malId) ?: return null
        val slug = AniStream.slugify(anime.titleEnglish?.takeIf { it.isNotBlank() } ?: anime.title)
        val page = if (slug.isEmpty()) "$BASE/watch/$id" else "$BASE/watch/$id/$slug"
        return if (episode != null && episode > 0) "$page?ep=$episode" else page
    }

    companion object {
        const val BASE = "https://anixo.live"
    }
}
