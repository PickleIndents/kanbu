package com.ricky.kanbu.data.jikan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder

// ---- Models (Jikan v4, https://docs.api.jikan.moe) ----

@Serializable
data class JikanList<T>(val data: List<T> = emptyList(), val pagination: Pagination? = null)

@Serializable
data class JikanSingle<T>(val data: T)

@Serializable
data class Pagination(@SerialName("has_next_page") val hasNextPage: Boolean = false)

@Serializable
data class Images(val jpg: ImageSet? = null)

@Serializable
data class ImageSet(
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("large_image_url") val largeImageUrl: String? = null,
)

@Serializable
data class Named(@SerialName("mal_id") val malId: Int = 0, val name: String = "")

@Serializable
data class Broadcast(
    val day: String? = null,
    val time: String? = null,
    val timezone: String? = null,
    val string: String? = null,
)

@Serializable
data class Anime(
    @SerialName("mal_id") val malId: Int,
    val title: String = "",
    @SerialName("title_english") val titleEnglish: String? = null,
    val images: Images? = null,
    val type: String? = null,
    val episodes: Int? = null,
    val status: String? = null,
    val airing: Boolean = false,
    val score: Double? = null,
    val rank: Int? = null,
    val members: Int? = null,
    val synopsis: String? = null,
    val season: String? = null,
    val year: Int? = null,
    val duration: String? = null,
    val rating: String? = null,
    val broadcast: Broadcast? = null,
    val genres: List<Named> = emptyList(),
    val studios: List<Named> = emptyList(),
) {
    val imageUrl: String? get() = images?.jpg?.largeImageUrl ?: images?.jpg?.imageUrl
}

@Serializable
data class CharacterRole(
    val character: CharacterRef,
    val role: String = "",
    @SerialName("voice_actors") val voiceActors: List<VoiceActor> = emptyList(),
)

@Serializable
data class CharacterRef(
    @SerialName("mal_id") val malId: Int,
    val name: String = "",
    val images: Images? = null,
) {
    val imageUrl: String? get() = images?.jpg?.imageUrl
}

@Serializable
data class VoiceActor(val person: Person, val language: String = "")

@Serializable
data class Person(val name: String = "")

@Serializable
data class Recommendation(val entry: AnimeRef)

@Serializable
data class AnimeRef(
    @SerialName("mal_id") val malId: Int,
    val title: String = "",
    val images: Images? = null,
) {
    val imageUrl: String? get() = images?.jpg?.largeImageUrl ?: images?.jpg?.imageUrl
}

class JikanHttpException(val code: Int) : Exception("Jikan returned HTTP $code")

// ---- API ----

/** Read-only anime data from Jikan v4. Throttled to stay under Jikan's 3 requests/second limit. */
class JikanApi(private val http: OkHttpClient, private val json: Json) {

    private val base = "https://api.jikan.moe/v4"
    private val gate = Mutex()
    private var lastRequestAt = 0L

    suspend fun seasonNow(page: Int = 1): List<Anime> = list("/seasons/now?page=$page&sfw=true")
    suspend fun upcoming(page: Int = 1): List<Anime> = list("/seasons/upcoming?page=$page&sfw=true")
    suspend fun topAiring(page: Int = 1): List<Anime> = list("/top/anime?filter=airing&page=$page&sfw=true")
    suspend fun topAllTime(page: Int = 1): List<Anime> = list("/top/anime?page=$page&sfw=true")
    suspend fun popular(page: Int = 1): List<Anime> = list("/top/anime?filter=bypopularity&page=$page&sfw=true")

    /** [day] is one of monday..sunday. */
    suspend fun schedule(day: String): List<Anime> = list("/schedules?filter=$day&sfw=true&limit=25")

    suspend fun search(query: String, page: Int = 1): List<Anime> {
        val q = URLEncoder.encode(query, "UTF-8")
        return list("/anime?q=$q&page=$page&sfw=true&order_by=members&sort=desc")
    }

    suspend fun anime(id: Int): Anime = single("/anime/$id/full")
    suspend fun characters(id: Int): List<CharacterRole> = list("/anime/$id/characters")
    suspend fun recommendations(id: Int): List<Recommendation> = list("/anime/$id/recommendations")
    suspend fun random(): Anime = single("/random/anime")

    private suspend inline fun <reified T> list(path: String): List<T> =
        json.decodeFromString<JikanList<T>>(get(path)).data

    private suspend inline fun <reified T> single(path: String): T =
        json.decodeFromString<JikanSingle<T>>(get(path)).data

    private suspend fun throttle() = gate.withLock {
        val wait = lastRequestAt + 400 - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastRequestAt = System.currentTimeMillis()
    }

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (attempt in 0 until 3) {
            throttle()
            val request = Request.Builder()
                .url(base + path)
                .header("User-Agent", "Kanbu/0.1 (Android)")
                .build()
            // Network errors (server unreachable) are thrown straight away so the caller can fall back to MAL.
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) return@withContext body
                // 429 (rate limited) and 5xx are worth retrying; anything else is final.
                if (response.code != 429 && response.code < 500) throw JikanHttpException(response.code)
                lastError = JikanHttpException(response.code)
            }
            delay(1000L * (attempt + 1))
        }
        throw lastError ?: IOException("Couldn't reach Jikan")
    }
}
