package com.ricky.kanbu.data

import com.ricky.kanbu.data.anilist.AniListApi
import com.ricky.kanbu.data.anilist.AniListException
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.CharacterRole
import com.ricky.kanbu.data.jikan.JikanApi
import com.ricky.kanbu.data.jikan.JikanHttpException
import com.ricky.kanbu.data.jikan.Recommendation
import com.ricky.kanbu.data.mal.MalCatalog
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Where anime data comes from, in order: AniList (no key, has characters and air times),
 * Jikan (unofficial MAL API), then MyAnimeList's official API (needs the Client ID).
 * A source that's unreachable is tried last for the next five minutes, so the app
 * doesn't sit on the same timeout over and over.
 */
class Catalog(private val anilist: AniListApi, private val jikan: JikanApi, private val mal: MalCatalog) {

    private val downUntil = ConcurrentHashMap<String, Long>()

    private class Source<T>(val name: String, val enabled: Boolean, val call: suspend () -> T)

    private fun <T> al(call: suspend () -> T) = Source("anilist", true, call)
    private fun <T> jk(call: suspend () -> T) = Source("jikan", true, call)
    private fun <T> ml(call: suspend () -> T) = Source("mal", mal.isAvailable, call)

    suspend fun seasonNow() = first(al { anilist.seasonNow() }, jk { jikan.seasonNow() }, ml { mal.seasonNow() })
    suspend fun upcoming() = first(al { anilist.upcoming() }, jk { jikan.upcoming() }, ml { mal.ranking("upcoming") })
    suspend fun topAiring() = first(al { anilist.topAiring() }, jk { jikan.topAiring() }, ml { mal.ranking("airing") })
    suspend fun popular() = first(al { anilist.popular() }, jk { jikan.popular() }, ml { mal.ranking("bypopularity") })
    suspend fun topAllTime() = first(al { anilist.topAllTime() }, jk { jikan.topAllTime() }, ml { mal.ranking("all") })
    suspend fun schedule(day: String) = first(al { anilist.schedule(day) }, jk { jikan.schedule(day) }, ml { mal.schedule(day) })
    suspend fun search(query: String) = first(al { anilist.search(query) }, jk { jikan.search(query) }, ml { mal.search(query) })
    suspend fun anime(id: Int): Anime = first(al { anilist.anime(id) }, jk { jikan.anime(id) }, ml { mal.anime(id) })
    suspend fun characters(id: Int): List<CharacterRole> = first(al { anilist.characters(id) }, jk { jikan.characters(id) })
    suspend fun recommendations(id: Int): List<Recommendation> =
        first(al { anilist.recommendations(id) }, jk { jikan.recommendations(id) }, ml { mal.recommendations(id) })
    suspend fun random(): Anime = first(al { anilist.random() }, jk { jikan.random() }, ml { mal.ranking("bypopularity").random() })

    // AnYme-style Discover and Calendar rows. These need AniList's extra data; MAL fills in where it can.
    suspend fun topTv() = first(al { anilist.topByFormat("TV") }, ml { mal.ranking("tv") })
    suspend fun topMovies() = first(al { anilist.topByFormat("MOVIE") }, ml { mal.ranking("movie") })
    suspend fun byGenre(genre: String) = first(al { anilist.byGenre(genre) })
    suspend fun recentlyAired() = first(al { anilist.recentlyAired() })
    suspend fun airingThisWeek() = first(al { anilist.airingThisWeek() })
    suspend fun airingFor(malIds: List<Int>) = first(al { anilist.airingFor(malIds) })

    // AnYme's search modes
    suspend fun advancedSearch(filter: com.ricky.kanbu.data.anilist.SearchFilter) = first(al { anilist.advancedSearch(filter) })
    suspend fun seasonal(season: String, year: Int, genres: Set<String>) = first(al { anilist.seasonal(season, year, genres) })
    suspend fun genresFor(malIds: List<Int>) = first(al { anilist.genresFor(malIds) })
    suspend fun byTag(tag: String) = first(al { anilist.byTag(tag) })
    suspend fun byStudio(name: String) = first(al { anilist.byStudio(name) })
    suspend fun songs(malId: Int) = first(ml { mal.songs(malId) }, jk { jikan.songs(malId) })
    suspend fun news(malId: Int) = first(Source("malweb", true) { mal.news(malId) }, jk { jikan.news(malId) })
    suspend fun videos(malId: Int) = first(al { anilist.videos(malId) })

    private suspend fun <T> first(vararg sources: Source<T>): T {
        val now = System.currentTimeMillis()
        // Healthy sources first, recently failing ones last (but still tried).
        val ordered = sources.filter { it.enabled }.sortedBy { (downUntil[it.name] ?: 0L) > now }
        var lastError: Exception? = null
        for (source in ordered) {
            try {
                return source.call()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (isUnreachable(e)) downUntil[source.name] = System.currentTimeMillis() + 5 * 60_000
            }
        }
        throw IOException(
            when {
                lastError is IOException || (lastError != null && isUnreachable(lastError)) ->
                    "Couldn't load anime data. Check your connection and try again."
                else -> lastError?.message ?: "Couldn't load anime data."
            }
        )
    }

    private fun isUnreachable(e: Exception) = when (e) {
        is AniListException -> e.unreachable
        is JikanHttpException -> e.code >= 500 || e.code == 429
        is IOException -> true
        else -> false
    }
}
