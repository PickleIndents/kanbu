package com.ricky.kanbu.data

import com.ricky.kanbu.data.anilist.AniListApi
import com.ricky.kanbu.data.anilist.AiredEpisode
import com.ricky.kanbu.data.anilist.AniListException
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.CharacterRole
import com.ricky.kanbu.data.jikan.JikanApi
import com.ricky.kanbu.data.jikan.JikanHttpException
import com.ricky.kanbu.data.jikan.Recommendation
import com.ricky.kanbu.data.mal.MalCatalog
import java.io.IOException
import kotlinx.coroutines.async
import java.util.concurrent.ConcurrentHashMap

/** Sources in order AniList, Jikan, MAL; one that fails is tried last for five minutes. */
class Catalog(
    val anilist: AniListApi, private val jikan: JikanApi, private val mal: MalCatalog, val cache: ApiCache,
    private val youtube: com.ricky.kanbu.data.search.YouTubeSearch? = null,
    private val aniZip: AniZip? = null,
) {

    private val downUntil = ConcurrentHashMap<String, Long>()

    private suspend inline fun <reified T> cached(key: String, ttl: Long, noinline fetch: suspend () -> T): T =
        cache.get(key, ttl, kotlinx.serialization.serializer<T>(), fetch)

    private val LISTS = 6 * ApiCache.HOUR

    private class Source<T>(val name: String, val enabled: Boolean, val call: suspend () -> T)

    private fun <T> al(call: suspend () -> T) = Source("anilist", true, call)
    private fun <T> jk(call: suspend () -> T) = Source("jikan", true, call)
    private fun <T> ml(call: suspend () -> T) = Source("mal", mal.isAvailable, call)

    suspend fun seasonNow(): List<Anime> = cached("season", LISTS) { first(al { anilist.seasonNow() }, jk { jikan.seasonNow() }, ml { mal.seasonNow() }) }
    suspend fun upcoming(): List<Anime> = cached("upcoming", LISTS) { first(al { anilist.upcoming() }, jk { jikan.upcoming() }, ml { mal.ranking("upcoming") }) }
    suspend fun topAiring(): List<Anime> = cached("airing", LISTS) { first(al { anilist.topAiring() }, jk { jikan.topAiring() }, ml { mal.ranking("airing") }) }
    suspend fun popular(): List<Anime> = cached("popular", LISTS) { first(al { anilist.popular() }, jk { jikan.popular() }, ml { mal.ranking("bypopularity") }) }
    suspend fun topAllTime(): List<Anime> = cached("top", LISTS) { first(al { anilist.topAllTime() }, jk { jikan.topAllTime() }, ml { mal.ranking("all") }) }
    suspend fun schedule(day: String): List<Anime> =
        cached("schedule/$day", ApiCache.HOUR) { first(al { anilist.schedule(day) }, jk { jikan.schedule(day) }, ml { mal.schedule(day) }) }
    suspend fun search(query: String): List<Anime> =
        cached("search/${query.trim().lowercase()}", ApiCache.HOUR) { first(al { anilist.search(query) }, jk { jikan.search(query) }, ml { mal.search(query) }) }
    /** AniList's live feed of list updates (not cached: it's a feed). */
    suspend fun globalActivity(page: Int = 1): List<com.ricky.kanbu.data.anilist.ActivityItem> = anilist.globalActivity(page)
    suspend fun anime(id: Int): Anime = cached("anime-v2/$id", ApiCache.DAY) { first(al { anilist.anime(id) }, jk { jikan.anime(id) }, ml { mal.anime(id) }) }
    /**
     * A character's page from AniList. [characterId] is Kanbu's ID (AniList ID + offset, or a MAL ID that
     * is looked up on AniList by [name] within the anime [animeId]).
     */
    suspend fun character(characterId: Int, name: String, animeId: Int): com.ricky.kanbu.data.anilist.CharacterInfo =
        cached("character-v3/$characterId", 3 * ApiCache.DAY) {
            val aniListId = if (characterId >= com.ricky.kanbu.data.local.ANILIST_CHARACTER_OFFSET) characterId - com.ricky.kanbu.data.local.ANILIST_CHARACTER_OFFSET
            else anilist.findCharacterId(name, animeId) ?: throw AniListException("Couldn't find $name on AniList")
            anilist.character(aniListId)
        }

    suspend fun characters(id: Int): List<CharacterRole> = cached("chars-hd/$id", 3 * ApiCache.DAY) { first(al { anilist.characters(id) }, jk { jikan.characters(id) }) }
    suspend fun recommendations(id: Int): List<Recommendation> =
        cached("recs/$id", 3 * ApiCache.DAY) { first(al { anilist.recommendations(id) }, jk { jikan.recommendations(id) }, ml { mal.recommendations(id) }) }
    /** One page of the full list, for the "View all" grid; page 1 falls back to Jikan/MAL, later pages are AniList only. */
    suspend fun recommendationsPage(id: Int, page: Int): List<Recommendation> = cached("recs/$id/p$page", 3 * ApiCache.DAY) {
        if (page == 1) first(al { anilist.recommendations(id, 1, 30) }, jk { jikan.recommendations(id) }, ml { mal.recommendations(id) })
        else first(al { anilist.recommendations(id, page, 30) })
    }
    /** Never cached: it should be a different show each time. */
    suspend fun random(): Anime = first(al { anilist.random() }, jk { jikan.random() }, ml { mal.ranking("bypopularity").random() })

    suspend fun topTv(): List<Anime> = cached("tv", LISTS) { first(al { anilist.topByFormat("TV") }, ml { mal.ranking("tv") }) }
    suspend fun topMovies(): List<Anime> = cached("movies", LISTS) { first(al { anilist.topByFormat("MOVIE") }, ml { mal.ranking("movie") }) }
    suspend fun byGenre(genre: String, page: Int = 1): List<Anime> = cached("genre/$genre/p$page", LISTS) { first(al { anilist.byGenre(genre, page) }) }
    suspend fun decade(startYear: Int): List<Anime> = cached("decade/$startYear", LISTS) { first(al { anilist.decade(startYear) }, jk { jikan.decade(startYear) }) }
    suspend fun recentlyAired(): List<AiredEpisode> = cached("recent", 15 * ApiCache.MIN) { first(al { anilist.recentlyAired() }) }
    /** The "View All" page: two weeks of episodes, a page at a time. */
    suspend fun recentlyAiredPage(page: Int): List<AiredEpisode> =
        cached("recent/p$page", 15 * ApiCache.MIN) { first(al { anilist.recentlyAired(hours = 14 * 24, pageNo = page) }) }

    /** Later pages of a list screen (page 1 comes from the list's own loader, with its fallbacks). AniList only. */
    suspend fun listPage(kind: String, arg: String, page: Int): List<Anime> = cached("list/$kind/$arg/p$page", LISTS) { listPageUncached(kind, arg, page) }

    private suspend fun listPageUncached(kind: String, arg: String, page: Int): List<Anime> = first(al {
        when (kind) {
            "season" -> anilist.seasonNow(page)
            "airing" -> anilist.topAiring(page)
            "tv" -> anilist.topByFormat("TV", page)
            "movies" -> anilist.topByFormat("MOVIE", page)
            "popular" -> anilist.popular(page)
            "upcoming" -> anilist.upcoming(page)
            "genre" -> anilist.byGenre(arg, page)
            "tag" -> anilist.byTag(arg, page)
            "decade" -> anilist.decade(arg.toInt(), page)
            else -> anilist.topAllTime(page)
        }
    })
    suspend fun datesFor(malIds: List<Int>): Map<Int, com.ricky.kanbu.data.anilist.ShowDates> =
        cached("dates-v2/${malIds.sorted().joinToString(",")}", 6 * ApiCache.HOUR) { anilist.datesFor(malIds) }
    suspend fun airingThisWeek(): List<Anime> = cached("week", ApiCache.HOUR) { first(al { anilist.airingThisWeek() }) }
    suspend fun airingFor(malIds: List<Int>): List<Anime> =
        cached("airingfor/${malIds.sorted().joinToString(",")}", ApiCache.HOUR) { first(al { anilist.airingFor(malIds) }) }

    suspend fun advancedSearch(filter: com.ricky.kanbu.data.anilist.SearchFilter): List<Anime> =
        cached("adv/$filter", ApiCache.HOUR) { first(al { anilist.advancedSearch(filter) }) }
    suspend fun seasonal(season: String, year: Int, genres: Set<String>): List<Anime> =
        cached("seasonal/$season/$year/${genres.sorted()}", LISTS) { first(al { anilist.seasonal(season, year, genres) }) }
    suspend fun genresFor(malIds: List<Int>): Map<Int, List<String>> =
        cached("genresfor/${malIds.sorted().joinToString(",")}", 7 * ApiCache.DAY) { first(al { anilist.genresFor(malIds) }) }
    suspend fun byTag(tag: String, page: Int = 1): List<Anime> = cached("tag/$tag/p$page", LISTS) { first(al { anilist.byTag(tag, page) }) }
    suspend fun byStudio(name: String): List<Anime> = cached("studio/$name", LISTS) { first(al { anilist.byStudio(name) }) }
    suspend fun songs(malId: Int): List<Song> = cached("songs/$malId", 7 * ApiCache.DAY) { first(ml { mal.songs(malId) }, jk { jikan.songs(malId) }) }
    // MAL's own API and website first; Jikan (a MAL mirror) only as a backup, since it's often down.
    suspend fun pictures(malId: Int): List<String> =
        cached("pictures/$malId", 7 * ApiCache.DAY) { first(ml { mal.pictures(malId) }, jk { jikan.pictures(malId) }) }
    suspend fun stills(malId: Int): List<Still> = cached("stills/$malId", 7 * ApiCache.DAY) { anilist.stills(malId) }
    /** Every episode with its name, description and thumbnail (ani.zip, gaps filled from AniList); fails only if both sources do. */
    suspend fun episodes(anime: Anime): List<EpisodeInfo> = kotlinx.coroutines.coroutineScope {
        val stills = async { runCatching { stills(anime.malId) } }
        val infos = runCatching { cached("episodes/${anime.malId}", ApiCache.DAY) { aniZip?.episodes(anime.malId).orEmpty() } }
        val s = stills.await()
        if (infos.isFailure && s.isFailure) throw IOException("Couldn't load episodes. Check your connection and try again.")
        buildEpisodeList(infos.getOrDefault(emptyList()), s.getOrDefault(emptyList()), anime.episodes, (anime.nextEpisode ?: 1) - 1)
    }
    suspend fun malReviews(malId: Int): List<Review> =
        cached("reviews-mal/$malId", ApiCache.DAY) { first(Source("malweb", true) { mal.reviews(malId) }, jk { jikan.reviews(malId) }) }
    suspend fun aniListReviews(malId: Int): List<Review> = cached("reviews-al/$malId", ApiCache.DAY) { anilist.reviews(malId) }
    suspend fun news(malId: Int): List<NewsItem> = cached("news-v3/$malId", ApiCache.DAY) { first(Source("malweb", true) { mal.news(malId) }, jk { jikan.news(malId) }) }
    /**
     * Trailer and episodes (AniList), opening/ending music videos (MAL via Jikan), YouTube searches for theme songs
     * without a music video, and one for the soundtrack. Each part is optional: one source failing leaves the rest.
     */
    suspend fun videos(malId: Int): List<VideoItem> = cached("videos-v5/$malId", 7 * ApiCache.DAY) {
        val aniList = runCatching { anilist.videos(malId) }
        val malVideos = runCatching { jikan.youtubeVideos(malId) }.getOrDefault(emptyList())
        val music = malVideos.filter { it.kind == VideoItem.MUSIC }
        val promos = malVideos.filter { it.kind == VideoItem.PROMO }
        val songs = runCatching { songs(malId) }.getOrDefault(emptyList())
        val title = runCatching { anime(malId).let { it.titleEnglish ?: it.title } }.getOrNull()
        fun search(q: String) = "https://www.youtube.com/results?search_query=" + android.net.Uri.encode(q)
        // Songs MAL has no music video for still get a search, so every OP/ED is one tap away.
        val songSearches = songs.filter { s -> music.none { m -> m.title.contains(s.cleanText.substringBefore(" by ").trim('"', ' '), ignoreCase = true) } }
            .map { s ->
                VideoItem(
                    (if (s.opening) "Opening: " else "Ending: ") + s.cleanText, null,
                    search(listOfNotNull(title, s.cleanText.substringBefore(" by ").trim('"')).joinToString(" ") + if (s.opening) " opening" else " ending"),
                    "YouTube search", kind = VideoItem.SONG_SEARCH,
                )
            }
        val ost = title?.let { VideoItem("Original Soundtrack (OST)", null, search("$it OST"), "YouTube search", kind = VideoItem.OST) }
        val fromAniList = aniList.getOrDefault(emptyList())
        // AniList's trailer is usually one of MAL's promos too; keep it once.
        val trailers = fromAniList.filter { it.trailer }.filter { t -> promos.none { youtubeIdOf(it.url) == youtubeIdOf(t.url) } }
        // YouTube only: trailers, teasers, announcements (MAL's "PV"s are trailers), openings/endings and the soundtrack.
        val youtubeTrailers = trailers.filter { com.ricky.kanbu.data.youtubeId(it.url) != null }
        val keptPromos = promos.filter { PROMO_KINDS.containsMatchIn(it.title) }
        // Theme songs and the soundtrack open the top YouTube result itself (with its thumbnail) when one is found.
        val resolved = kotlinx.coroutines.coroutineScope {
            (songSearches + listOfNotNull(ost)).map { item ->
                async {
                    val query = android.net.Uri.parse(item.url).getQueryParameter("search_query")
                    val id = query?.let { youtube?.firstVideo(it) }
                    if (id == null) item
                    else item.copy(url = "https://www.youtube.com/watch?v=$id", thumbnail = com.ricky.kanbu.data.youtubeThumbnail(id), site = "YouTube")
                }
            }.map { it.await() }
        }
        val all = youtubeTrailers + keptPromos + music + resolved
        if (all.isEmpty()) aniList.getOrThrow() else all
    }

    private val PROMO_KINDS = Regex("""trailer|teaser|announce|\bpv\b|promo""", RegexOption.IGNORE_CASE)

    private fun youtubeIdOf(url: String) = com.ricky.kanbu.data.youtubeId(url) ?: url

    private suspend fun <T> first(vararg sources: Source<T>): T {
        val now = System.currentTimeMillis()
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
