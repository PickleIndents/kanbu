package com.ricky.kanbu.data.search

import com.ricky.kanbu.data.jikan.Anime

/**
 * Links straight to a show's episode on justanime.to. Its pages are keyed by AniList ID
 * ("/watch/<anilistId>/<slug>/episode/<n>"; the slug must be there but is only for looks), so this
 * reuses AniStream's remembered MAL-to-AniList lookup.
 */
class JustAnime(private val aniStream: AniStream) {
    /** The episode page (or the show page when [episode] is unknown); null when AniList has no match. */
    suspend fun pageFor(anime: Anime, episode: Int?): String? {
        val id = aniStream.anilistId(anime.malId) ?: return null
        val slug = AniStream.slugify(anime.titleEnglish?.takeIf { it.isNotBlank() } ?: anime.title).ifEmpty { "anime" }
        return if (episode != null && episode > 0) "$BASE/watch/$id/$slug/episode/$episode" else "$BASE/anime/$id/$slug"
    }

    companion object {
        const val BASE = "https://justanime.to"
    }
}
