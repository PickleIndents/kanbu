package com.ricky.kanbu.data.search

import com.ricky.kanbu.data.jikan.Anime

/**
 * Links straight to a show's episode on animex.one. Its pages are keyed by AniList ID
 * ("/watch/<title>-<anilistId>-episode-<n>"; the title part is only for looks), so this reuses
 * AniStream's remembered MAL-to-AniList lookup.
 */
class AnimeX(private val aniStream: AniStream) {
    /** The episode page (or the show page when [episode] is unknown); null when AniList has no match. */
    suspend fun pageFor(anime: Anime, episode: Int?): String? {
        val id = aniStream.anilistId(anime.malId) ?: return null
        val slug = AniStream.slugify(anime.titleEnglish?.takeIf { it.isNotBlank() } ?: anime.title).ifEmpty { "anime" } + "-$id"
        return if (episode != null && episode > 0) "$BASE/watch/$slug-episode-$episode" else "$BASE/anime/$slug"
    }

    companion object {
        const val BASE = "https://animex.one"
    }
}
