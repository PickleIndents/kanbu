package com.ricky.kanbu.data.anilist

import com.ricky.kanbu.data.ContentFilter
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.AnimeRef
import com.ricky.kanbu.data.jikan.Broadcast
import com.ricky.kanbu.data.jikan.CharacterRef
import com.ricky.kanbu.data.jikan.CharacterRole
import com.ricky.kanbu.data.jikan.ImageSet
import com.ricky.kanbu.data.jikan.Images
import com.ricky.kanbu.data.jikan.Named
import com.ricky.kanbu.data.jikan.Person
import com.ricky.kanbu.data.jikan.Recommendation
import com.ricky.kanbu.data.jikan.RelatedAnime
import com.ricky.kanbu.data.jikan.StreamLink
import com.ricky.kanbu.data.jikan.VoiceActor
import com.ricky.kanbu.data.local.ANILIST_CHARACTER_OFFSET
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Serializable
data class AlResponse<T>(val data: T? = null, val errors: List<AlError>? = null)

@Serializable
data class AlError(val message: String = "", val status: Int? = null)

@Serializable
data class AlPageData(@SerialName("Page") val page: AlPage)

@Serializable
data class AlPage(
    val media: List<AlMedia> = emptyList(),
    val airingSchedules: List<AlAiring> = emptyList(),
)

@Serializable
data class AlReviewData(@SerialName("Media") val media: AlReviewMedia? = null)

@Serializable
data class AlReviewMedia(val reviews: AlReviewPage? = null)

@Serializable
data class AlReviewPage(val nodes: List<AlReview> = emptyList())

@Serializable
data class AlReview(
    val summary: String? = null,
    val body: String? = null,
    val score: Int? = null,
    val rating: Int? = null,
    val createdAt: Long? = null,
    val siteUrl: String? = null,
    val user: AlReviewUser? = null,
)

@Serializable
data class AlReviewUser(val name: String = "", val avatar: AlReviewAvatar? = null)

@Serializable
data class AlReviewAvatar(val medium: String? = null)

@Serializable
data class AlVideoData(@SerialName("Media") val media: AlVideos? = null)

@Serializable
data class AlVideos(val trailer: AlTrailer? = null, val streamingEpisodes: List<AlStreamingEpisode> = emptyList())

@Serializable
data class AlTrailer(val id: String? = null, val site: String? = null, val thumbnail: String? = null)

@Serializable
data class AlStreamingEpisode(val title: String? = null, val thumbnail: String? = null, val url: String? = null, val site: String? = null)

@Serializable
data class AlStudioData(@SerialName("Studio") val studio: AlStudio? = null)

@Serializable
data class AlStudio(val name: String = "", val media: AlStudioMedia = AlStudioMedia())

@Serializable
data class AlStudioMedia(val pageInfo: AlPageInfo = AlPageInfo(), val nodes: List<AlMedia> = emptyList())

@Serializable
data class AlPageInfo(val hasNextPage: Boolean = false)

@Serializable
data class AlMediaData(@SerialName("Media") val media: AlMedia? = null)

@Serializable
data class AlAiring(val airingAt: Long = 0, val episode: Int = 0, val media: AlMedia? = null)

/**
 * [start]/[end] are YYYYMMDD (month/day 0 when unknown); [nextAiringAt] is epoch seconds;
 * [aired] is how many episodes are out while it's airing (the next episode's number - 1).
 */
@Serializable
data class ShowDates(val start: Int? = null, val nextAiringAt: Long? = null, val end: Int? = null, val aired: Int? = null)

@Serializable
data class AlMedia(
    val id: Int = 0,
    val idMal: Int? = null,
    val title: AlTitle = AlTitle(),
    val coverImage: AlCover? = null,
    val format: String? = null,
    val episodes: Int? = null,
    val status: String? = null,
    val averageScore: Int? = null,
    val popularity: Int? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val isAdult: Boolean = false,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val studios: AlStudios? = null,
    val synonyms: List<String>? = null,
    val nextAiringEpisode: AlNextEpisode? = null,
    val startDate: AlFuzzyDate? = null,
    /** Average episode length in minutes. */
    val duration: Int? = null,
    val endDate: AlFuzzyDate? = null,
    val externalLinks: List<AlLink> = emptyList(),
    val characters: AlCharacters? = null,
    val recommendations: AlRecommendations? = null,
    val bannerImage: String? = null,
    val relations: AlRelations? = null,
    val stats: AlStats? = null,
)

@Serializable
data class AlStats(val scoreDistribution: List<AlScoreCount> = emptyList())

/** [score] is 10..100 in steps of 10; [amount] is how many users gave it. */
@Serializable
data class AlScoreCount(val score: Int = 0, val amount: Int = 0)

@Serializable
data class AlRelations(val edges: List<AlRelationEdge> = emptyList())

@Serializable
data class AlRelationEdge(val relationType: String? = null, val node: AlMedia? = null)

@Serializable
data class AiredEpisode(val anime: Anime, val episode: Int, val airedAt: Long)

@Serializable
data class AlTitle(val romaji: String? = null, val english: String? = null, val native: String? = null)

@Serializable
data class AlCover(val large: String? = null, val extraLarge: String? = null, val medium: String? = null)

@Serializable
data class AlStudios(val nodes: List<AlName> = emptyList())

@Serializable
data class AlName(val name: String = "")

@Serializable
data class AlNextEpisode(val airingAt: Long = 0, val episode: Int = 0)

@Serializable
data class AlLink(
    val site: String = "",
    val url: String? = null,
    val type: String? = null,
    val language: String? = null,
    val notes: String? = null,
    val icon: String? = null,
    val color: String? = null,
)

@Serializable
data class AlCharacters(val edges: List<AlCharacterEdge> = emptyList(), val pageInfo: AlPageInfo = AlPageInfo())

@Serializable
data class AlCharacterEdge(
    val role: String? = null,
    val node: AlCharacter? = null,
    val voiceActors: List<AlStaff> = emptyList(),
)

@Serializable
data class AlCharacter(val id: Int = 0, val name: AlFullName = AlFullName(), val image: AlCover? = null)

@Serializable
data class AlStaff(val name: AlFullName = AlFullName())

@Serializable
data class AlFullName(val full: String? = null)

@Serializable
data class AlRecommendations(val nodes: List<AlRecommendationNode> = emptyList())

@Serializable
data class AlRecommendationNode(val mediaRecommendation: AlMedia? = null)

/** AniList scores how strongly a tag applies (0-100); below this the match is too loose to list. */
const val MIN_TAG_RANK = 60

/** 40 pages of 50: past any real show, short of hammering AniList for a broken one. */
private const val MAX_CHARACTER_PAGES = 40

class AniListException(message: String, val unreachable: Boolean = false) : Exception(message)

/** [formats] are AniList formats: TV, MOVIE, SPECIAL... */
data class SearchFilter(
    val formats: Set<String> = emptySet(),
    val minScore: Int? = null,
    val genres: Set<String> = emptySet(),
    val fromYear: Int? = null,
    val minEpisodes: Int? = null,
    val tags: Set<String> = emptySet(),
) {
    val count: Int get() = formats.size + genres.size + tags.size + listOfNotNull(minScore, fromYear, minEpisodes).size
}

/** Shows without a MAL ID are left out, so the app keeps using MAL IDs and list sync lines up. */
class AniListApi(private val http: OkHttpClient, private val json: Json) {

    private val endpoint = "https://graphql.anilist.co"

    private val listFields = """
        id idMal title { romaji english native } coverImage { large extraLarge } format episodes status
        averageScore popularity season seasonYear isAdult nextAiringEpisode { airingAt episode }
    """.trimIndent()

    suspend fun seasonNow(pageNo: Int = 1): List<Anime> {
        val (season, year) = currentSeason()
        return page("season: $season, seasonYear: $year, sort: POPULARITY_DESC", pageNo = pageNo)
    }

    suspend fun upcoming(pageNo: Int = 1): List<Anime> = page("status: NOT_YET_RELEASED, sort: POPULARITY_DESC", pageNo = pageNo)
    suspend fun topAiring(pageNo: Int = 1): List<Anime> = page("status: RELEASING, sort: SCORE_DESC", pageNo = pageNo)
    suspend fun popular(pageNo: Int = 1): List<Anime> = page("sort: POPULARITY_DESC", pageNo = pageNo)
    suspend fun topAllTime(pageNo: Int = 1): List<Anime> = page("sort: SCORE_DESC", pageNo = pageNo)

    /**
     * Best-rated shows that started in the ten years from [startYear]. Older decades have far fewer AniList users,
     * so the popularity floor (which keeps out shows rated by a handful of people) drops with age.
     */
    suspend fun decade(startYear: Int, pageNo: Int = 1): List<Anime> {
        val minPopularity = when {
            startYear < 1970 -> 500
            startYear < 1980 -> 1000
            startYear < 1990 -> 3000
            else -> 5000
        }
        // FuzzyDateInt YYYYMMDD: 19900000 sits before every 1990 date, 20000000 before every 2000 one.
        return page(
            "format_not: MUSIC, startDate_greater: ${startYear * 10000}, startDate_lesser: ${(startYear + 10) * 10000}, " +
                "popularity_greater: $minPopularity, sort: SCORE_DESC",
            pageNo = pageNo,
        )
    }

    suspend fun topByFormat(format: String, pageNo: Int = 1): List<Anime> = page("format: $format, sort: SCORE_DESC", pageNo = pageNo)

    suspend fun byGenre(genre: String, pageNo: Int = 1): List<Anime> = page(
        "genre: \$genre, sort: POPULARITY_DESC",
        pageNo = pageNo,
        varDecl = "(\$genre: String)",
        variables = buildJsonObject { put("genre", genre) },
    )

    /** Episodes aired in the last [hours], newest first; [pageNo] walks further back within that window. */
    suspend fun recentlyAired(hours: Int = 48, pageNo: Int = 1): List<AiredEpisode> {
        val now = Instant.now().epochSecond
        val query = """
            query { Page(page: $pageNo, perPage: 50) { airingSchedules(airingAt_greater: ${now - hours * 3600}, airingAt_lesser: $now, sort: TIME_DESC) {
              airingAt episode media { $listFields } } } }
        """.trimIndent()
        return post<AlPageData>(query).page.airingSchedules
            .mapNotNull { a ->
                val m = a.media ?: return@mapNotNull null
                if (!ContentFilter.allows(m.isAdult) || m.idMal == null) return@mapNotNull null
                AiredEpisode(m.toAnime(), a.episode, a.airingAt)
            }
            .distinctBy { it.anime.malId }
    }

    /** Not-airing shows are left out. */
    suspend fun airingFor(malIds: List<Int>): List<Anime> {
        if (malIds.isEmpty()) return emptyList()
        return malIds.chunked(50).flatMap { chunk ->
            page("idMal_in: ${chunk.joinToString(",", "[", "]")}, status: RELEASING", perPage = 50)
        }.filter { it.nextAiringAt != null }.sortedBy { it.nextAiringAt }
    }

    suspend fun airingThisWeek(): List<Anime> {
        val now = Instant.now().epochSecond
        val query = """
            query { Page(perPage: 50) { airingSchedules(airingAt_greater: $now, airingAt_lesser: ${now + 7 * 86400}, sort: TIME) {
              airingAt episode media { $listFields } } } }
        """.trimIndent()
        return post<AlPageData>(query).page.airingSchedules
            .mapNotNull { a ->
                val m = a.media ?: return@mapNotNull null
                if (!ContentFilter.allows(m.isAdult) || m.idMal == null) return@mapNotNull null
                m.toAnime(airingOverride = a)
            }
            .distinctBy { it.malId }
    }

    suspend fun search(query: String): List<Anime> = page(
        "search: \$search, sort: [SEARCH_MATCH, POPULARITY_DESC]",
        varDecl = "(\$search: String)",
        variables = buildJsonObject { put("search", query.take(80)) },
        fields = "$listFields description(asHtml: false)",
    )

    suspend fun advancedSearch(filter: SearchFilter): List<Anime> {
        val args = buildList {
            if (filter.formats.isNotEmpty()) add("format_in: [${filter.formats.joinToString(",")}]")
            // AniList's _greater filters include the value itself, so these are "at least" filters.
            filter.minScore?.let { add("averageScore_greater: ${it * 10}") }
            if (filter.genres.isNotEmpty()) add("genre_in: \$genres")
            if (filter.tags.isNotEmpty()) add("tag_in: \$tags, minimumTagRank: $MIN_TAG_RANK")
            filter.fromYear?.let { add("startDate_greater: ${it * 10000}") } // FuzzyDateInt YYYYMMDD
            filter.minEpisodes?.let { add("episodes_greater: $it") }
            add("sort: POPULARITY_DESC")
        }.joinToString(", ")
        return withVars(args, filter.genres, filter.tags)
    }

    suspend fun seasonal(season: String, year: Int, genres: Set<String> = emptySet()): List<Anime> {
        val args = buildList {
            add("season: $season, seasonYear: $year")
            if (genres.isNotEmpty()) add("genre_in: \$genres")
            add("sort: POPULARITY_DESC")
        }.joinToString(", ")
        return withVars(args, genres)
    }

    /** Start dates and next episode times for list shows (the list doesn't store them), 50 at a time. */
    suspend fun datesFor(malIds: List<Int>): Map<Int, ShowDates> =
        malIds.distinct().chunked(50).flatMap { chunk ->
            val query = "query { Page(perPage: 50) { media(type: ANIME, idMal_in: ${chunk.joinToString(",", "[", "]")}) " +
                "{ idMal startDate { year month day } endDate { year month day } nextAiringEpisode { airingAt episode } } } }"
            post<AlPageData>(query).page.media
        }.mapNotNull { m ->
            val id = m.idMal ?: return@mapNotNull null
            fun ymd(d: AlFuzzyDate?) = d?.year?.let { y -> y * 10000 + (d.month ?: 0) * 100 + (d.day ?: 0) }
            val next = m.nextAiringEpisode?.takeIf { it.airingAt > 0 }
            id to ShowDates(ymd(m.startDate), next?.airingAt, ymd(m.endDate), next?.episode?.minus(1)?.takeIf { it >= 0 })
        }.toMap()

    /** The list itself doesn't store genres. */
    suspend fun genresFor(malIds: List<Int>): Map<Int, List<String>> =
        malIds.distinct().chunked(50).flatMap { chunk ->
            page("idMal_in: ${chunk.joinToString(",", "[", "]")}", fields = "id idMal isAdult genres")
        }.associate { it.malId to it.genres.map { g -> g.name } }

    suspend fun byTag(tag: String, pageNo: Int = 1): List<Anime> = page(
        "tag: \$tag, minimumTagRank: $MIN_TAG_RANK, sort: POPULARITY_DESC",
        pageNo = pageNo,
        varDecl = "(\$tag: String)",
        variables = buildJsonObject { put("tag", tag) },
    )

    /** AniList's most-liked reviews of the show (up to 25). Scores are out of 100 there, so they're halved to tens here. */
    suspend fun reviews(malId: Int): List<com.ricky.kanbu.data.Review> {
        val query = "query (\$id: Int) { Media(idMal: \$id, type: ANIME) { reviews(sort: [RATING_DESC], perPage: 25) { nodes { " +
            "summary body score rating createdAt siteUrl user { name avatar { medium } } } } } }"
        val m = post<AlReviewData>(query, buildJsonObject { put("id", malId) }).media ?: return emptyList()
        return m.reviews?.nodes.orEmpty().map {
            com.ricky.kanbu.data.Review(
                source = com.ricky.kanbu.data.Review.ANILIST,
                author = it.user?.name.orEmpty().ifBlank { "AniList user" },
                avatar = it.user?.avatar?.medium,
                score = it.score?.takeIf { s -> s > 0 }?.let { s -> ((s + 5) / 10).coerceIn(1, 10) },
                summary = it.summary.orEmpty().trim(),
                body = com.ricky.kanbu.data.cleanReviewText(it.body.orEmpty()),
                date = it.createdAt ?: 0L,
                url = it.siteUrl.orEmpty(),
                helpful = it.rating ?: 0,
            )
        }
    }

    /** Episode stills (the streaming sites' episode thumbnails): the same query as [videos], so one fetch serves both. */
    suspend fun stills(malId: Int): List<com.ricky.kanbu.data.Still> {
        val query = "query (\$id: Int) { Media(idMal: \$id, type: ANIME) { trailer { id site thumbnail } streamingEpisodes { title thumbnail url site } } }"
        val m = post<AlVideoData>(query, buildJsonObject { put("id", malId) }).media ?: return emptyList()
        return m.streamingEpisodes.mapNotNull { e ->
            e.thumbnail?.takeIf { it.isNotBlank() }?.let { com.ricky.kanbu.data.Still(e.title ?: "Episode", it.replaceFirst("http://", "https://")) }
        }.distinctBy { it.url }
    }

    suspend fun videos(malId: Int): List<com.ricky.kanbu.data.VideoItem> {
        val query = "query (\$id: Int) { Media(idMal: \$id, type: ANIME) { trailer { id site thumbnail } streamingEpisodes { title thumbnail url site } } }"
        val m = post<AlVideoData>(query, buildJsonObject { put("id", malId) }).media ?: return emptyList()
        val trailer = m.trailer?.takeIf { it.id != null }?.let { t ->
            val url = when (t.site) {
                "youtube" -> "https://www.youtube.com/watch?v=${t.id}"
                "dailymotion" -> "https://www.dailymotion.com/video/${t.id}"
                else -> null
            }
            url?.let {
                val thumb = if (t.site == "youtube") com.ricky.kanbu.data.youtubeThumbnail(t.id!!) else t.thumbnail
                com.ricky.kanbu.data.VideoItem("Trailer", thumb, it, t.site!!.replaceFirstChar { c -> c.uppercase() }, trailer = true)
            }
        }
        val episodes = m.streamingEpisodes.mapNotNull { e ->
            e.url?.let { com.ricky.kanbu.data.VideoItem(e.title ?: "Episode", e.thumbnail, it.replaceFirst("http://", "https://"), e.site ?: "") }
        }
        return listOfNotNull(trailer) + episodes
    }

    suspend fun byStudio(name: String): List<Anime> {
        val all = mutableListOf<Anime>()
        for (pageNo in 1..4) {
            val query = "query (\$name: String) { Studio(search: \$name) { name media(sort: POPULARITY_DESC, isMain: true, page: $pageNo, perPage: 50) " +
                "{ pageInfo { hasNextPage } nodes { $listFields } } } }"
            val studio = post<AlStudioData>(query, buildJsonObject { put("name", name) }).studio
                ?: throw AniListException("AniList doesn't know the studio $name")
            all += studio.media.nodes.filter { it.idMal != null && ContentFilter.allows(it.isAdult) }.map { it.toAnime() }
            if (!studio.media.pageInfo.hasNextPage) break
        }
        return all.distinctBy { it.malId }
    }

    private suspend fun withVars(args: String, genres: Set<String> = emptySet(), tags: Set<String> = emptySet()): List<Anime> {
        if (genres.isEmpty() && tags.isEmpty()) return page(args)
        val decl = listOfNotNull(
            "\$genres: [String]".takeIf { genres.isNotEmpty() },
            "\$tags: [String]".takeIf { tags.isNotEmpty() },
        ).joinToString(", ", "(", ")")
        val vars = buildJsonObject {
            if (genres.isNotEmpty()) putJsonArray("genres") { genres.forEach { add(it) } }
            if (tags.isNotEmpty()) putJsonArray("tags") { tags.forEach { add(it) } }
        }
        return page(args, varDecl = decl, variables = vars)
    }

    /** [day] is monday..sunday of the current week, in the phone's time zone. */
    suspend fun schedule(day: String): List<Anime> {
        val zone = ZoneId.systemDefault()
        val weekStart = LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val date = weekStart.plusDays(DayOfWeek.valueOf(day.uppercase()).ordinal.toLong())
        val from = date.atStartOfDay(zone).toEpochSecond()
        val to = date.plusDays(1).atStartOfDay(zone).toEpochSecond()
        val query = """
            query { Page(perPage: 50) { airingSchedules(airingAt_greater: ${from - 1}, airingAt_lesser: $to, sort: TIME) {
              airingAt episode media { $listFields } } } }
        """.trimIndent()
        return post<AlPageData>(query).page.airingSchedules
            .mapNotNull { airing ->
                val media = airing.media ?: return@mapNotNull null
                if (!ContentFilter.allows(media.isAdult) || media.idMal == null) return@mapNotNull null
                media.toAnime(airingOverride = airing)
            }
            .distinctBy { it.malId }
    }

    suspend fun anime(malId: Int): Anime {
        val query = """
            query { Media(idMal: $malId, type: ANIME) { $listFields description(asHtml: false) genres duration
              synonyms studios(isMain: true) { nodes { name } } externalLinks { site url type language notes icon color } bannerImage
              relations { edges { relationType node { idMal type format isAdult title { romaji english native } coverImage { large } } } }
              stats { scoreDistribution { score amount } } } }
        """.trimIndent()
        return media(query).toAnime()
    }

    /** Every character AniList lists for the show, 50 a page (capped at [MAX_CHARACTER_PAGES] pages). */
    suspend fun characters(malId: Int): List<CharacterRole> {
        val edges = mutableListOf<AlCharacterEdge>()
        var pageNo = 1
        while (pageNo <= MAX_CHARACTER_PAGES) {
            val query = """
                query { Media(idMal: $malId, type: ANIME) { characters(page: $pageNo, perPage: 50, sort: [ROLE, RELEVANCE, ID]) { pageInfo { hasNextPage }
                  edges { role node { id name { full } image { large medium } } voiceActors(language: JAPANESE, sort: [RELEVANCE, ID]) { name { full } } } } } }
            """.trimIndent()
            val page = media(query).characters ?: break
            edges += page.edges
            if (!page.pageInfo.hasNextPage) break
            pageNo++
        }
        return edges.mapNotNull { edge ->
            val node = edge.node ?: return@mapNotNull null
            CharacterRole(
                // Offset keeps AniList character IDs apart from MAL/Jikan ones (and positive, as the sync server needs).
                character = CharacterRef(ANILIST_CHARACTER_OFFSET + node.id, node.name.full ?: "", Images(ImageSet(node.image?.medium, node.image?.large))),
                role = edge.role?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "",
                voiceActors = edge.voiceActors.mapNotNull { va -> va.name.full?.let { VoiceActor(Person(it), "Japanese") } },
            )
        }
    }

    // The signed-in user's own list (used by the MAL → AniList sync). Every call needs their [token].

    suspend fun viewer(token: String): AlViewer =
        post<AlViewerData>("query { Viewer { id name avatar { medium } } }", token = token).viewer
            ?: throw AniListException("AniList didn't say who's signed in")

    /** AniList IDs for MyAnimeList IDs, 50 at a time; shows AniList can't match are left out. */
    suspend fun idsForMal(malIds: List<Int>): Map<Int, Int> {
        val found = mutableMapOf<Int, Int>()
        malIds.distinct().chunked(50).forEach { chunk ->
            val query = "query (\$ids: [Int]) { Page(perPage: 50) { media(idMal_in: \$ids, type: ANIME) { id idMal } } }"
            val vars = buildJsonObject { putJsonArray("ids") { chunk.forEach { add(it) } } }
            post<AlIdPage>(query, vars).page.media.forEach { m -> m.idMal?.let { found[it] = m.id } }
        }
        return found
    }

    /** Every anime on the user's list, scores out of 100. */
    suspend fun userList(token: String, userId: Int): List<AlListEntry> {
        val entries = mutableListOf<AlListEntry>()
        var chunk = 1
        while (chunk <= 20) {
            val query = """
                query { MediaListCollection(userId: $userId, type: ANIME, chunk: $chunk, perChunk: 500) { hasNextChunk
                  lists { entries { id mediaId status progress score(format: POINT_100) media { id idMal } } } } }
            """.trimIndent()
            val collection = post<AlListCollectionData>(query, token = token).collection ?: break
            entries += collection.lists.flatMap { it.entries }
            if (!collection.hasNextChunk) break
            chunk++
        }
        // A show can sit in a custom list as well as its status list.
        return entries.distinctBy { it.id }
    }

    /** Adds or updates a show on the user's list. [score100] is out of 100; null leaves the score as it is. */
    suspend fun saveListEntry(token: String, mediaId: Int, status: String, progress: Int, score100: Int?) {
        val scoreArg = if (score100 != null) ", scoreRaw: $score100" else ""
        val query = "mutation { SaveMediaListEntry(mediaId: $mediaId, status: $status, progress: $progress$scoreArg) { id } }"
        post<AlSaveData>(query, token = token)
    }

    suspend fun deleteListEntry(token: String, entryId: Int) {
        post<AlDeleteData>("mutation { DeleteMediaListEntry(id: $entryId) { deleted } }", token = token)
    }

    /** AniList's global feed of anime list updates, newest first, without 18+ shows unless they're turned on. */
    suspend fun globalActivity(pageNo: Int = 1): List<ActivityItem> = activityFeed(pageNo, following = null)

    /** List updates from the people the signed-in user follows on AniList (and their own), newest first. */
    suspend fun followingActivity(token: String, pageNo: Int = 1): List<ActivityItem> = activityFeed(pageNo, following = token)

    /** [following]: a sign-in token for the Following feed; null for everyone. */
    private suspend fun activityFeed(pageNo: Int, following: String?): List<ActivityItem> {
        val filter = if (following != null) "isFollowing: true, " else ""
        val query = """
            query { Page(page: $pageNo, perPage: 30) { activities(${filter}type: ANIME_LIST, sort: ID_DESC) { ... on ListActivity {
              id status progress createdAt likeCount replyCount user { name avatar { medium } }
              media { idMal isAdult title { romaji english } coverImage { medium } } } } } }
        """.trimIndent() + "\n# ${System.currentTimeMillis() / 20_000}" // a fresh feed every 20 s, past the answer cache
        return post<AlActivityData>(query, token = following).page.activities.filterNotNull().mapNotNull { a ->
            val m = a.media ?: return@mapNotNull null
            if (!ContentFilter.allows(m.isAdult)) return@mapNotNull null
            ActivityItem(
                id = a.id,
                userName = a.user?.name.orEmpty(),
                avatarUrl = a.user?.avatar?.medium,
                action = activityAction(a.status, a.progress),
                animeMalId = m.idMal,
                animeTitle = m.title.english ?: m.title.romaji ?: "",
                coverUrl = m.coverImage?.medium,
                createdAt = a.createdAt,
                likes = a.likeCount,
                replies = a.replyCount,
            )
        }
    }

    /** A character's page by AniList ID: facts, description, the anime they're in and their voice actors. */
    suspend fun character(aniListId: Int): CharacterInfo {
        val query = """
            query { Character(id: $aniListId) { id name { full native alternative } image { large medium } description
              gender age bloodType dateOfBirth { year month day } favourites siteUrl
              media(type: ANIME, sort: [POPULARITY_DESC], perPage: 25) { edges { characterRole
                node { idMal format isAdult title { romaji english native } coverImage { large } }
                voiceActors(sort: [RELEVANCE, ID]) { id name { full } image { large medium } languageV2 } } } } }
        """.trimIndent()
        return post<AlCharacterData>(query).character?.toInfo() ?: throw AniListException("AniList doesn't have this character")
    }

    /**
     * Finds a MyAnimeList character on AniList, which has no MAL IDs for characters: first among the
     * characters of the anime they were found in, then by a name search.
     */
    suspend fun findCharacterId(name: String, animeMalId: Int): Int? {
        if (animeMalId > 0) {
            val query = """
                query { Media(idMal: $animeMalId, type: ANIME) { characters(perPage: 100, sort: [ROLE, RELEVANCE, ID]) { nodes { id name { full native alternative } } } } }
            """.trimIndent()
            val nodes = runCatching { post<AlMediaCharacters>(query).media?.characters?.nodes.orEmpty() }.getOrDefault(emptyList())
            nodes.firstOrNull { n -> (listOf(n.name.full, n.name.native) + n.name.alternative).any { it != null && sameName(it, name) } }
                ?.let { return it.id }
        }
        val search = """
            query (${'$'}q: String) { Page(perPage: 10) { characters(search: ${'$'}q) { id name { full native alternative } } } }
        """.trimIndent()
        val found = post<AlSearchCharacters>(search, buildJsonObject { put("q", name) }).page.characters
        return (found.firstOrNull { n -> n.name.full?.let { sameName(it, name) } == true } ?: found.firstOrNull())?.id
    }

    suspend fun recommendations(malId: Int, pageNo: Int = 1, perPage: Int = 15): List<Recommendation> {
        val query = """
            query { Media(idMal: $malId, type: ANIME) { recommendations(page: $pageNo, perPage: $perPage, sort: RATING_DESC) {
              nodes { mediaRecommendation { idMal format isAdult title { romaji english native } coverImage { large } } } } } }
        """.trimIndent()
        return media(query).recommendations?.nodes.orEmpty().mapNotNull { node ->
            val rec = node.mediaRecommendation ?: return@mapNotNull null
            val id = rec.idMal ?: return@mapNotNull null
            if (!ContentFilter.allows(rec.isAdult)) return@mapNotNull null
            Recommendation(AnimeRef(id, rec.title.romaji ?: "", Images(ImageSet(rec.coverImage?.large, rec.coverImage?.large)), rec.title.english, rec.title.native, formatType(rec.format)))
        }
    }

    /** A random show from the 2,500 most popular. */
    suspend fun random(): Anime {
        val pageNo = (1..2500).random()
        return page("sort: POPULARITY_DESC", perPage = 1, pageNo = pageNo).firstOrNull()
            ?: throw AniListException("Couldn't pick a random show")
    }

    private suspend fun page(
        args: String,
        perPage: Int = 50,
        pageNo: Int = 1,
        varDecl: String = "",
        variables: JsonObject? = null,
        fields: String = listFields,
    ): List<Anime> {
        val query = "query $varDecl { Page(page: $pageNo, perPage: $perPage) { media(type: ANIME, ${if (ContentFilter.showAdult) "" else "isAdult: false, "}$args) { $fields } } }"
        return post<AlPageData>(query, variables).page.media
            .filter { it.idMal != null && ContentFilter.allows(it.isAdult) }
            .map { it.toAnime() }
            .distinctBy { it.malId }
    }

    private suspend fun media(query: String): AlMedia =
        post<AlMediaData>(query).media ?: throw AniListException("AniList doesn't have this show")

    /** [token]: an AniList sign-in, for the user's own list; those answers are never cached. */
    private suspend inline fun <reified T> post(query: String, variables: JsonObject? = null, token: String? = null): T {
        val body = buildJsonObject {
            put("query", JsonPrimitive(query))
            if (variables != null) put("variables", variables)
        }.toString()
        // Cache recent answers so scrolling back over the Genres rows doesn't re-fetch them.
        if (token == null) cache[body]?.takeIf { System.currentTimeMillis() - it.first < CACHE_MS }?.let { (_, cached) ->
            json.decodeFromString<AlResponse<T>>(cached).data?.let { return it }
        }
        val text = send(body, token)
        val response = json.decodeFromString<AlResponse<T>>(text)
        response.data?.let {
            if (token == null && response.errors.isNullOrEmpty()) {
                if (cache.size > 300) cache.clear()
                cache[body] = System.currentTimeMillis() to text
            }
            return it
        }
        val error = response.errors?.firstOrNull()
        throw AniListException(error?.message ?: "AniList returned no data", unreachable = (error?.status ?: 0) >= 500)
    }

    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String>>()
    private val CACHE_MS = 10 * 60_000L

    private suspend fun send(body: String, token: String? = null): String = withContext(Dispatchers.IO) {
        // AniList allows roughly 30-90 requests a minute; on "slow down", wait as long as it asks and retry.
        for (attempt in 0 until 4) {
            val request = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .apply { if (token != null) header("Authorization", "Bearer $token") }
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            val (code, text, retryAfter) = try {
                http.newCall(request).execute().use { r ->
                    Triple(r.code, r.body?.string().orEmpty(), r.header("Retry-After")?.toLongOrNull())
                }
            } catch (e: IOException) {
                throw AniListException("Couldn't reach AniList", unreachable = true)
            }
            when {
                code == 429 && attempt < 3 -> delay(((retryAfter ?: 5L).coerceIn(1L, 30L)) * 1000)
                code == 429 -> throw AniListException("AniList is busy. Try again in a minute.", unreachable = true)
                code >= 500 -> throw AniListException("AniList returned HTTP $code", unreachable = true)
                // GraphQL errors (including 404 "not found") come back as JSON with an errors list.
                else -> return@withContext text
            }
        }
        throw AniListException("AniList is busy. Try again in a minute.", unreachable = true)
    }

    private fun currentSeason(): Pair<String, Int> {
        val now = LocalDate.now()
        val season = when (now.monthValue) {
            in 1..3 -> "WINTER"
            in 4..6 -> "SPRING"
            in 7..9 -> "SUMMER"
            else -> "FALL"
        }
        return season to now.year
    }
}

/** AniList's format as Kanbu shows it: "TV", "Movie", "OVA"… */
internal fun formatType(format: String?): String? = when (format) {
    null -> null
    "TV" -> "TV"
    "TV_SHORT" -> "TV Short"
    "MOVIE" -> "Movie"
    "SPECIAL" -> "Special"
    "OVA", "ONA" -> format
    "MUSIC" -> "Music"
    else -> format.lowercase().replaceFirstChar { it.uppercase() }
}

internal fun AlMedia.toAnime(airingOverride: AlAiring? = null): Anime {
    val type = formatType(format)
    val statusText = when (status) {
        "RELEASING" -> "Currently Airing"
        "FINISHED" -> "Finished Airing"
        "NOT_YET_RELEASED" -> "Not yet aired"
        "CANCELLED" -> "Cancelled"
        "HIATUS" -> "On hiatus"
        else -> status
    }
    val next = airingOverride?.let { AlNextEpisode(it.airingAt, it.episode) } ?: nextAiringEpisode
    val nextText = next?.takeIf { it.airingAt > 0 }?.let { n ->
        val time = Instant.ofEpochSecond(n.airingAt).atZone(ZoneId.systemDefault())
        val day = time.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        "Ep ${n.episode} airs $day %02d:%02d".format(time.hour, time.minute)
    }
    return Anime(
        // Same wording as Jikan's ("24 min per ep"), so the info row reads the same from either source.
        duration = duration?.takeIf { it > 0 }?.let { m -> if (m >= 60) "${m / 60} hr ${m % 60} min per ep".replace(" 0 min", "") else "$m min per ep" },
        malId = idMal ?: 0,
        title = title.romaji ?: title.english ?: "",
        titleEnglish = title.english,
        titleNative = title.native,
        synonyms = synonyms.orEmpty().filter { it.isNotBlank() },
        images = Images(ImageSet(coverImage?.large, coverImage?.extraLarge ?: coverImage?.large)),
        type = type,
        episodes = episodes,
        status = statusText,
        airing = status == "RELEASING",
        score = averageScore?.let { it / 10.0 },
        members = popularity,
        synopsis = description?.let(::cleanDescription),
        season = season?.lowercase(),
        year = seasonYear,
        broadcast = nextText?.let { Broadcast(string = it) },
        genres = genres.map { Named(0, it) },
        studios = studios?.nodes.orEmpty().map { Named(0, it.name) },
        streaming = externalLinks
            .filter { it.type == "STREAMING" && !it.url.isNullOrBlank() && it.url.startsWith("https://") }
            .map { StreamLink(it.site, it.url!!, it.language, it.notes?.takeIf { n -> n.isNotBlank() }, it.icon, it.color) }
            .distinctBy { it.name },
        bannerUrl = bannerImage,
        // AniList scores 10..100 -> votes for 1..10
        scoreDistribution = stats?.scoreDistribution.orEmpty().takeIf { it.isNotEmpty() }?.let { list ->
            (1..10).map { s -> list.firstOrNull { it.score == s * 10 }?.amount ?: 0 }
        } ?: emptyList(),
        nextEpisode = next?.takeIf { it.airingAt > 0 }?.episode,
        nextAiringAt = next?.takeIf { it.airingAt > 0 }?.airingAt,
        related = relations?.edges.orEmpty().mapNotNull { edge ->
            val node = edge.node ?: return@mapNotNull null
            val id = node.idMal ?: return@mapNotNull null
            if (!ContentFilter.allows(node.isAdult)) return@mapNotNull null
            RelatedAnime(
                relation = edge.relationType.orEmpty().lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() },
                entry = AnimeRef(id, node.title.romaji ?: "", Images(ImageSet(node.coverImage?.large, node.coverImage?.large)), node.title.english, node.title.native, formatType(node.format)),
            )
        }.distinctBy { it.entry.malId },
    )
}

/** AniList descriptions contain light HTML (<br>, <i>) even with asHtml: false. */
internal fun cleanDescription(text: String): String =
    text.replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
