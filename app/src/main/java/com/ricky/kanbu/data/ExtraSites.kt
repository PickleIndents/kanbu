package com.ricky.kanbu.data

import android.net.Uri
import com.ricky.kanbu.data.jikan.StreamLink

/** A site's logo, from Google's favicon service (PNG, so Coil can show it). */
fun siteLogo(domain: String): String = "https://www.google.com/s2/favicons?sz=64&domain=$domain"

/** Sites shown on every show in the Watch picker's "Sites" tab. Each starts as a search link for the show; AnimePahe, AniStream, AnimeSuge, AniXo, JustAnime, Kuroko, AnimeX, AniPM and Yomi are resolved to the show's episode page on tap. */
object ExtraSites {
    const val ANIMEPAHE = "AnimePahe"
    const val ANISTREAM = "AniStream"
    const val ANIMESUGE = "AnimeSuge"
    const val ANIXO = "AniXo"
    const val JUSTANIME = "JustAnime"
    const val KUROKO = "Kuroko"
    const val ANIMEX = "AnimeX"
    const val ANIPM = "AniPM"
    const val YOMI = "Yomi"

    /** Sites whose tap is resolved to the show's episode page rather than opening the search link. */
    val resolved = setOf(ANIMEPAHE, ANISTREAM, ANIMESUGE, ANIXO, JUSTANIME, KUROKO, ANIMEX, ANIPM, YOMI)

    /** Marked "Recommended" in the Sites tab. */
    val recommended = setOf(ANIXO, ANISTREAM)

    private data class Site(val name: String, val searchUrl: String, val features: List<String>, val color: String? = null)

    private val sites = listOf(
        Site(ANIMEPAHE, "https://animepahe.ch/?s=", listOf("Hard subs", "Dub", "1080p")),
        // Its search page ignores URL queries; tapping it resolves the episode link instead (AniStream.pageFor).
        Site(ANISTREAM, "https://anistream.one/search?q=", listOf("Soft subs", "Dub", "1080p")),
        // Resolved by MAL ID on tap (AnimeSuge.pageFor); its search page is the fallback.
        Site(ANIMESUGE, "https://animesuge.cz/filter?keyword=", listOf("Soft subs", "Dub", "1080p")),
        // Keyed by AniList ID; resolved on tap (AniXo.pageFor), its browse search is the fallback.
        Site(ANIXO, "https://anixo.live/browse?search=", listOf("Sub", "Dub", "1080p")),
        // Keyed by AniList ID; resolved on tap (JustAnime.pageFor).
        Site(JUSTANIME, "https://justanime.to/search?query=", listOf("Sub", "Dub", "HD")),
        // Keyed by AniList ID; resolved on tap (Kuroko.pageFor).
        Site(KUROKO, "https://kuroko.cc/browse?q=", listOf("Sub", "Dub")),
        // Keyed by AniList ID; resolved on tap (AnimeX.pageFor).
        Site(ANIMEX, "https://animex.one/catalog?search=", listOf("Sub", "Dub")),
        // Redirects from the AniList ID; resolved on tap (AniPm.pageFor).
        Site(ANIPM, "https://anipm.pk/search?q=", listOf("Sub", "Dub")),
        // Keyed by AniList ID; resolved on tap (Yomi.pageFor).
        Site(YOMI, "https://yomi.to/search?q=", listOf("Sub", "Dub")),
    )

    val names: Set<String> = sites.map { it.name }.toSet()

    fun forTitle(title: String): List<StreamLink> = sites.map {
        StreamLink(
            name = it.name, url = it.searchUrl + Uri.encode(title), color = it.color,
            icon = Uri.parse(it.searchUrl).host?.let(::siteLogo), features = it.features,
        )
    }
}
