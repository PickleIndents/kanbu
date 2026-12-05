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

// ---- Models (AniList GraphQL, https://docs.anilist.co) ----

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

/** An episode that aired recently, for Discover's "Recently Released" row. */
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
data class AlCharacters(val edges: List<AlCharacterEdge> = emptyList())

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

class AniListException(message: String, val unreachable: Boolean = false) : Exception(message)

/** Filters for the advanced search. [formats] are AniList formats: TV, MOVIE, SPECIAL... */
data class SearchFilter(
    val formats: Set<String> = emptySet(),
    val minScore: Int? = null,
    val genres: Set<String> = emptySet(),
    val fromYear: Int? = null,
    val minEpisodes: Int? = null,
    /** AniList tags: demographics (Shounen...) and themes (Isekai, School...). */
    val tags: Set<String> = emptySet(),
) {
    val count: Int get() = formats.size + genres.size + tags.size + listOfNotNull(minScore, fromYear, minEpisodes).size
}

// ---- API ----

/**
 * AniList's free GraphQL API. No key needed. Every show carries its MyAnimeList ID (idMal),
 * so the rest of the app keeps using MAL IDs and list sync still lines up.
 * Shows without a MAL ID are left out.
 */
class AniListApi(private val http: OkHttpClient, private val json: Json) {

    private val endpoint = "https://graphql.anilist.co"

    private val listFields = """
        id idMal title { romaji english native } coverImage { large extraLarge } format episodes status
        averageScore popularity season seasonYear isAdult nextAiringEpisode { airingAt episode }
    """.trimIndent()

    suspend fun seasonNow(): List<Anime> {
        val (season, year) = currentSeason()
        return page("season: $season, seasonYear: $year, sort: POPULARITY_DESC")
    }

    suspend fun upcoming(): List<Anime> = page("status: NOT_YET_RELEASED, sort: POPULARITY_DESC")
    suspend fun topAiring(): List<Anime> = page("status: RELEASING, sort: SCORE_DESC")
    suspend fun popular(): List<Anime> = page("sort: POPULARITY_DESC")
    suspend fun topAllTime(): List<Anime> = page("sort: SCORE_DESC")

    /** Top rated of one format: TV, MOVIE, OVA... */
    suspend fun topByFormat(format: String): List<Anime> = page("format: $format, sort: SCORE_DESC")

    /** Most popular shows in a genre ("Action", "Slice of Life"...). */
    suspend fun byGenre(genre: String): List<Anime> = page(
        "genre: \$genre, sort: POPULARITY_DESC",
        varDecl = "(\$genre: String)",
        variables = buildJsonObject { put("genre", genre) },
    )

    /** Episodes that aired in the last [hours] hours, newest first. */
    suspend fun recentlyAired(hours: Int = 48): List<AiredEpisode> {
        val now = Instant.now().epochSecond
        val query = """
            query { Page(perPage: 50) { airingSchedules(airingAt_greater: ${now - hours * 3600}, airingAt_lesser: $now, sort: TIME_DESC) {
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

    /** Next airing episode for each of these MAL IDs (for the calendar's "My shows"). Not-airing shows are left out. */
    suspend fun airingFor(malIds: List<Int>): List<Anime> {
        if (malIds.isEmpty()) return emptyList()
        return malIds.chunked(50).flatMap { chunk ->
            page("idMal_in: ${chunk.joinToString(",", "[", "]")}, status: RELEASING", perPage = 50)
        }.filter { it.nextAiringAt != null }.sortedBy { it.nextAiringAt }
    }

    /** Everything airing from now through the next 7 days, in airing order (the calendar's "All"). */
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

    /** Title search; includes the synopsis so results can show it (AnYme's search rows). */
    suspend fun search(query: String): List<Anime> = page(
        "search: \$search, sort: [SEARCH_MATCH, POPULARITY_DESC]",
        varDecl = "(\$search: String)",
        variables = buildJsonObject { put("search", query.take(80)) },
        fields = "$listFields description(asHtml: false)",
    )

    /** AnYme's "Using Search Filters": type, minimum score, genres, start year, minimum episodes. */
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

    /** Any season, e.g. ("FALL", 2025), optionally narrowed to some genres. */
    suspend fun seasonal(season: String, year: Int, genres: Set<String> = emptySet()): List<Anime> {
        val args = buildList {
            add("season: $season, seasonYear: $year")
            if (genres.isNotEmpty()) add("genre_in: \$genres")
            add("sort: POPULARITY_DESC")
        }.joinToString(", ")
        return withVars(args, genres)
    }

    /** Genres for shows on your list (the list itself doesn't store them), for "Filter my Shows". */
    suspend fun genresFor(malIds: List<Int>): Map<Int, List<String>> =
        malIds.distinct().chunked(50).flatMap { chunk ->
            page("idMal_in: ${chunk.joinToString(",", "[", "]")}", fields = "id idMal isAdult genres")
        }.associate { it.malId to it.genres.map { g -> g.name } }

    /** Most popular shows with one tag ("Isekai", "Shounen"...), only where the tag really applies. */
    suspend fun byTag(tag: String): List<Anime> = page(
        "tag: \$tag, minimumTagRank: $MIN_TAG_RANK, sort: POPULARITY_DESC",
        varDecl = "(\$tag: String)",
        variables = buildJsonObject { put("tag", tag) },
    )

    /** The trailer and the episodes AniList links on streaming sites. */
    suspend fun videos(malId: Int): List<com.ricky.kanbu.data.VideoItem> {
        val query = "query (\$id: Int) { Media(idMal: \$id, type: ANIME) { trailer { id site thumbnail } streamingEpisodes { title thumbnail url site } } }"
        val m = post<AlVideoData>(query, buildJsonObject { put("id", malId) }).media ?: return emptyList()
        val trailer = m.trailer?.takeIf { it.id != null }?.let { t ->
            val url = when (t.site) {
                "youtube" -> "https://www.youtube.com/watch?v=${t.id}"
                "dailymotion" -> "https://www.dailymotion.com/video/${t.id}"
                else -> null
            }
            url?.let { com.ricky.kanbu.data.VideoItem("Trailer", t.thumbnail, it, t.site!!.replaceFirstChar { c -> c.uppercase() }, trailer = true) }
        }
        val episodes = m.streamingEpisodes.mapNotNull { e ->
            e.url?.let { com.ricky.kanbu.data.VideoItem(e.title ?: "Episode", e.thumbnail, it.replaceFirst("http://", "https://"), e.site ?: "") }
        }
        return listOfNotNull(trailer) + episodes
    }

    /** Everything a studio made (as main studio), most popular first; up to 200 shows. */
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

    /** Runs a page query that may use \$genres and/or \$tags list variables. */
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

    /** Episodes airing on [day] (monday..sunday) of the current week, in the phone's time zone. */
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
            query { Media(idMal: $malId, type: ANIME) { $listFields description(asHtml: false) genres
              synonyms studios(isMain: true) { nodes { name } } externalLinks { site url type language notes icon color } bannerImage
              relations { edges { relationType node { idMal type isAdult title { romaji english native } coverImage { large } } } }
              stats { scoreDistribution { score amount } } } }
        """.trimIndent()
        return media(query).toAnime()
    }

    suspend fun characters(malId: Int): List<CharacterRole> {
        val query = """
            query { Media(idMal: $malId, type: ANIME) { characters(perPage: 30, sort: [ROLE, RELEVANCE, ID]) {
              edges { role node { id name { full } image { medium } } voiceActors(language: JAPANESE, sort: [RELEVANCE, ID]) { name { full } } } } } }
        """.trimIndent()
        return media(query).characters?.edges.orEmpty().mapNotNull { edge ->
            val node = edge.node ?: return@mapNotNull null
            CharacterRole(
                // Offset keeps AniList character IDs apart from MAL/Jikan ones (and positive, as the sync server needs).
                character = CharacterRef(ANILIST_CHARACTER_OFFSET + node.id, node.name.full ?: "", Images(ImageSet(node.image?.medium, node.image?.large))),
                role = edge.role?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "",
                voiceActors = edge.voiceActors.mapNotNull { va -> va.name.full?.let { VoiceActor(Person(it), "Japanese") } },
            )
        }
    }

    suspend fun recommendations(malId: Int): List<Recommendation> {
        val query = """
            query { Media(idMal: $malId, type: ANIME) { recommendations(perPage: 15, sort: RATING_DESC) {
              nodes { mediaRecommendation { idMal isAdult title { romaji english native } coverImage { large } } } } } }
        """.trimIndent()
        return media(query).recommendations?.nodes.orEmpty().mapNotNull { node ->
            val rec = node.mediaRecommendation ?: return@mapNotNull null
            val id = rec.idMal ?: return@mapNotNull null
            if (!ContentFilter.allows(rec.isAdult)) return@mapNotNull null
            Recommendation(AnimeRef(id, rec.title.romaji ?: "", Images(ImageSet(rec.coverImage?.large, rec.coverImage?.large)), rec.title.english, rec.title.native))
        }
    }

    /** A random show from the 2,500 most popular. */
    suspend fun random(): Anime {
        val pageNo = (1..2500).random()
        return page("sort: POPULARITY_DESC", perPage = 1, pageNo = pageNo).firstOrNull()
            ?: throw AniListException("Couldn't pick a random show")
    }

    // ---- plumbing ----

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

    private suspend inline fun <reified T> post(query: String, variables: JsonObject? = null): T {
        val body = buildJsonObject {
            put("query", JsonPrimitive(query))
            if (variables != null) put("variables", variables)
        }.toString()
        // Recent answers are reused for a while, so scrolling back over the 78 Genres rows doesn't re-fetch them.
        cache[body]?.takeIf { System.currentTimeMillis() - it.first < CACHE_MS }?.let { (_, cached) ->
            json.decodeFromString<AlResponse<T>>(cached).data?.let { return it }
        }
        val text = send(body)
        val response = json.decodeFromString<AlResponse<T>>(text)
        response.data?.let {
            if (response.errors.isNullOrEmpty()) {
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

    private suspend fun send(body: String): String = withContext(Dispatchers.IO) {
        // AniList allows roughly 30-90 requests a minute; when it says "slow down", wait as long as it asks and retry.
        for (attempt in 0 until 4) {
            val request = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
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
        // Anime seasons follow the quarter a show starts in (October to December is Fall).
        val season = when (now.monthValue) {
            in 1..3 -> "WINTER"
            in 4..6 -> "SPRING"
            in 7..9 -> "SUMMER"
            else -> "FALL"
        }
        return season to now.year
    }
}

internal fun AlMedia.toAnime(airingOverride: AlAiring? = null): Anime {
    val type = when (format) {
        null -> null
        "TV" -> "TV"
        "TV_SHORT" -> "TV Short"
        "MOVIE" -> "Movie"
        "SPECIAL" -> "Special"
        "OVA", "ONA" -> format
        "MUSIC" -> "Music"
        else -> format.lowercase().replaceFirstChar { it.uppercase() }
    }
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
                entry = AnimeRef(id, node.title.romaji ?: "", Images(ImageSet(node.coverImage?.large, node.coverImage?.large)), node.title.english, node.title.native),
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
