package com.ricky.kanbu.data.mal

import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.AnimeRef
import com.ricky.kanbu.data.jikan.Broadcast
import com.ricky.kanbu.data.jikan.ImageSet
import com.ricky.kanbu.data.jikan.Images
import com.ricky.kanbu.data.jikan.Named
import com.ricky.kanbu.data.jikan.Recommendation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.time.LocalDate

// ---- Models for MAL's public (Client ID only) endpoints ----

@Serializable
data class MalCatalogPage(val data: List<MalCatalogItem> = emptyList())

@Serializable
data class MalCatalogItem(val node: MalAnime)

@Serializable
data class MalAnime(
    val id: Int,
    val title: String = "",
    @SerialName("main_picture") val mainPicture: MalPicture? = null,
    @SerialName("alternative_titles") val alternativeTitles: MalAltTitles? = null,
    val synopsis: String? = null,
    val mean: Double? = null,
    val rank: Int? = null,
    @SerialName("num_list_users") val members: Int? = null,
    @SerialName("media_type") val mediaType: String? = null,
    val status: String? = null,
    @SerialName("num_episodes") val numEpisodes: Int = 0,
    @SerialName("start_season") val startSeason: MalSeason? = null,
    val broadcast: MalBroadcast? = null,
    val genres: List<MalNamed> = emptyList(),
    val studios: List<MalNamed> = emptyList(),
    val rating: String? = null,
    val recommendations: List<MalCatalogItem> = emptyList(),
)

@Serializable
data class MalAltTitles(val en: String? = null)

@Serializable
data class MalSeason(val year: Int? = null, val season: String? = null)

@Serializable
data class MalBroadcast(
    @SerialName("day_of_the_week") val day: String? = null,
    @SerialName("start_time") val startTime: String? = null,
)

@Serializable
data class MalNamed(val id: Int = 0, val name: String = "")

/**
 * MyAnimeList's official API, used when Jikan can't be reached.
 * Needs only the Client ID (no sign-in). It has no character lists, so those stay Jikan-only.
 */
class MalCatalog(private val http: OkHttpClient, private val json: Json, private val clientId: String) {

    val isAvailable: Boolean get() = clientId.isNotBlank()

    private val base = "https://api.myanimelist.net/v2"
    private val listFields = "id,title,main_picture,alternative_titles,mean,media_type,num_episodes,status,start_season,broadcast"
    private val detailFields = "$listFields,synopsis,rank,num_list_users,genres,studios,rating,recommendations"

    suspend fun search(query: String): List<Anime> =
        page("/anime?q=${URLEncoder.encode(query.take(64), "UTF-8")}&limit=50&fields=$listFields")

    suspend fun ranking(type: String): List<Anime> = page("/anime/ranking?ranking_type=$type&limit=50&fields=$listFields")

    suspend fun seasonNow(): List<Anime> {
        val (year, season) = currentSeason()
        return page("/anime/season/$year/$season?sort=anime_num_list_users&limit=100&fields=$listFields")
    }

    /** MAL has no schedule endpoint, so this filters this season's shows by broadcast day. */
    suspend fun schedule(day: String): List<Anime> {
        val (year, season) = currentSeason()
        return fetch<MalCatalogPage>("/anime/season/$year/$season?sort=anime_num_list_users&limit=300&fields=$listFields")
            .data.map { it.node }
            .filter { it.broadcast?.day == day && it.status == "currently_airing" }
            .map { it.toAnime() }
    }

    suspend fun anime(id: Int): Anime = fetch<MalAnime>("/anime/$id?fields=$detailFields").toAnime()

    suspend fun recommendations(id: Int): List<Recommendation> =
        fetch<MalAnime>("/anime/$id?fields=recommendations").recommendations.map { rec ->
            Recommendation(
                AnimeRef(rec.node.id, rec.node.title, Images(ImageSet(rec.node.mainPicture?.medium, rec.node.mainPicture?.large)))
            )
        }

    private suspend fun page(path: String): List<Anime> = fetch<MalCatalogPage>(path).data.map { it.node.toAnime() }

    private suspend inline fun <reified T> fetch(path: String): T = json.decodeFromString(get(path))

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        if (!isAvailable) throw MalException("No MyAnimeList Client ID in this build")
        val request = Request.Builder().url(base + path).header("X-MAL-CLIENT-ID", clientId).build()
        try {
            http.newCall(request).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw MalException("MyAnimeList returned HTTP ${r.code}")
                body
            }
        } catch (e: IOException) {
            throw MalException("Couldn't reach MyAnimeList")
        }
    }

    private fun currentSeason(): Pair<Int, String> {
        val now = LocalDate.now()
        val season = when (now.monthValue) {
            in 1..3 -> "winter"
            in 4..6 -> "spring"
            in 7..9 -> "summer"
            else -> "fall"
        }
        return now.year to season
    }
}

internal fun MalAnime.toAnime(): Anime {
    val type = when (mediaType) {
        null -> null
        "tv", "ova", "ona" -> mediaType.uppercase()
        "movie" -> "Movie"
        "special" -> "Special"
        "music" -> "Music"
        else -> mediaType.replaceFirstChar { it.uppercase() }
    }
    val statusText = when (status) {
        "currently_airing" -> "Currently Airing"
        "finished_airing" -> "Finished Airing"
        "not_yet_aired" -> "Not yet aired"
        else -> status
    }
    val broadcastText = broadcast?.day?.let { d ->
        "${d.replaceFirstChar { it.uppercase() }}s" + (broadcast.startTime?.let { " at $it (JST)" } ?: "")
    }
    return Anime(
        malId = id,
        title = title,
        titleEnglish = alternativeTitles?.en?.takeIf { it.isNotBlank() },
        images = Images(ImageSet(mainPicture?.medium, mainPicture?.large)),
        type = type,
        episodes = numEpisodes.takeIf { it > 0 },
        status = statusText,
        airing = status == "currently_airing",
        score = mean,
        rank = rank,
        members = members,
        synopsis = synopsis,
        season = startSeason?.season,
        year = startSeason?.year,
        rating = rating,
        broadcast = Broadcast(day = broadcast?.day, time = broadcast?.startTime, string = broadcastText),
        genres = genres.map { Named(it.id, it.name) },
        studios = studios.map { Named(it.id, it.name) },
    )
}
