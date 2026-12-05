package com.ricky.kanbu.data.anilist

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
import kotlinx.serialization.json.put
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
    val nextAiringEpisode: AlNextEpisode? = null,
    val characters: AlCharacters? = null,
    val recommendations: AlRecommendations? = null,
)

@Serializable
data class AlTitle(val romaji: String? = null, val english: String? = null)

@Serializable
data class AlCover(val large: String? = null, val extraLarge: String? = null, val medium: String? = null)

@Serializable
data class AlStudios(val nodes: List<AlName> = emptyList())

@Serializable
data class AlName(val name: String = "")

@Serializable
data class AlNextEpisode(val airingAt: Long = 0, val episode: Int = 0)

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

class AniListException(message: String, val unreachable: Boolean = false) : Exception(message)

// ---- API ----

/**
 * AniList's free GraphQL API. No key needed. Every show carries its MyAnimeList ID (idMal),
 * so the rest of the app keeps using MAL IDs and list sync still lines up.
 * Shows without a MAL ID are left out.
 */
class AniListApi(private val http: OkHttpClient, private val json: Json) {

    private val endpoint = "https://graphql.anilist.co"

    private val listFields = """
        id idMal title { romaji english } coverImage { large extraLarge } format episodes status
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

    suspend fun search(query: String): List<Anime> = page(
        "search: \$search, sort: [SEARCH_MATCH, POPULARITY_DESC]",
        varDecl = "(\$search: String)",
        variables = buildJsonObject { put("search", query.take(80)) },
    )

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
                if (media.isAdult || media.idMal == null) return@mapNotNull null
                media.toAnime(airingOverride = airing)
            }
            .distinctBy { it.malId }
    }

    suspend fun anime(malId: Int): Anime {
        val query = """
            query { Media(idMal: $malId, type: ANIME) { $listFields description(asHtml: false) genres
              studios(isMain: true) { nodes { name } } } }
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
              nodes { mediaRecommendation { idMal isAdult title { romaji } coverImage { large } } } } } }
        """.trimIndent()
        return media(query).recommendations?.nodes.orEmpty().mapNotNull { node ->
            val rec = node.mediaRecommendation ?: return@mapNotNull null
            val id = rec.idMal ?: return@mapNotNull null
            if (rec.isAdult) return@mapNotNull null
            Recommendation(AnimeRef(id, rec.title.romaji ?: "", Images(ImageSet(rec.coverImage?.large, rec.coverImage?.large))))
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
    ): List<Anime> {
        val query = "query $varDecl { Page(page: $pageNo, perPage: $perPage) { media(type: ANIME, isAdult: false, $args) { $listFields } } }"
        return post<AlPageData>(query, variables).page.media
            .filter { it.idMal != null && !it.isAdult }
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
        val text = send(body)
        val response = json.decodeFromString<AlResponse<T>>(text)
        response.data?.let { return it }
        val error = response.errors?.firstOrNull()
        throw AniListException(error?.message ?: "AniList returned no data", unreachable = (error?.status ?: 0) >= 500)
    }

    private suspend fun send(body: String): String = withContext(Dispatchers.IO) {
        for (attempt in 0 until 2) {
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
                code == 429 && attempt == 0 -> delay(((retryAfter ?: 2L).coerceAtMost(10L)) * 1000)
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
    )
}

/** AniList descriptions contain light HTML (<br>, <i>) even with asHtml: false. */
internal fun cleanDescription(text: String): String =
    text.replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
