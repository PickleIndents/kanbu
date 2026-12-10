package com.ricky.kanbu.data.search

import android.content.Context
import com.ricky.kanbu.data.debrid.DebridFile
import com.ricky.kanbu.data.debrid.DebridManager
import com.ricky.kanbu.data.debrid.DebridService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** Null resolution shows every quality. */
enum class QualityChoice(val label: String, val resolution: Int?) {
    ALL("All", null),
    UHD("4K", 2160),
    FHD("1080p", 1080),
    HD("720p", 720),
}

enum class AudioChoice(val key: String, val label: String) {
    SUB("sub", "Sub"),
    DUB("dub", "Dub"),
    ANY("any", "Any"),
}

@Serializable
data class EpisodeSource(
    val title: String = "",
    val infoHash: String = "",
    val magnet: String = "",
    val seeders: Int = 0,
    val size: String = "",
    val sizeBytes: Long = 0,
    val trusted: Boolean = false,
    /** "exact" (just this episode) or "pack" (a batch that contains it). */
    val match: String = "exact",
    val season: Int? = null,
    /** sub, dub, dual or raw. */
    val audio: String = "sub",
    val resolution: Int? = null,
    val codec: String = "unknown",
    val source: String = "unknown",
    val tenBit: Boolean = false,
    val multiSub: Boolean = false,
    /** Null when the service can't say. */
    val cached: Boolean? = null,
) {
    val isPack: Boolean get() = match == "pack"
}

data class EpisodeResults(val sources: List<EpisodeSource>, val searchedTitle: String?, val season: Int?, val skippedFeeds: Int)

class EpisodeSearchException(message: String) : Exception(message)

@Serializable private data class FeedAttempt(val title: String = "", val urls: List<String> = emptyList())
@Serializable private data class FeedPlan(val season: Int? = null, val attempts: List<FeedAttempt> = emptyList())
@Serializable private data class RankResponse(
    val count: Int = 0,
    val season: Int? = null,
    val searchedTitle: String? = null,
    val badFeeds: Int = 0,
    val results: List<EpisodeSource> = emptyList(),
)
@Serializable private data class PickResponse(val index: Int? = null)
@Serializable private data class ErrorResponse(val error: String? = null)

class EpisodeSearch(
    context: Context,
    http: OkHttpClient,
    json: Json,
    private val debrid: DebridManager,
    private val mal: com.ricky.kanbu.data.mal.MalAuth,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    // The server accepts a signed-in MAL user (rate-limited per account) or the owner's token.
    private val client = EpisodeSearchClient(http, json, { baseUrl }, { token }, { if (mal.loggedIn.value) mal.accessToken() else null })

    /** The build's default unless changed in Settings. */
    var baseUrl: String
        get() = prefs.getString("base_url", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_URL
        set(value) = prefs.edit().putString("base_url", value.trim().trimEnd('/').ifBlank { null }).apply()

    /** The build's default unless set in Settings. */
    var token: String
        get() = prefs.getString("token", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_TOKEN
        set(value) = prefs.edit().putString("token", value.trim().ifBlank { null }).apply()

    val isConfigured: Boolean get() = baseUrl.isNotBlank() && (mal.loggedIn.value || token.isNotBlank())

    var audio: AudioChoice
        get() = runCatching { AudioChoice.valueOf(prefs.getString("audio", null) ?: "") }.getOrDefault(AudioChoice.SUB)
        set(value) = prefs.edit().putString("audio", value.name).apply()

    var quality: QualityChoice
        get() = runCatching { QualityChoice.valueOf(prefs.getString("quality", null) ?: "") }.getOrDefault(QualityChoice.ALL)
        set(value) = prefs.edit().putString("quality", value.name).apply()

    /** Only TorBox and Premiumize can say what's cached. */
    var cachedOnly: Boolean
        get() = prefs.getBoolean("cached_only", true)
        set(value) = prefs.edit().putBoolean("cached_only", value).apply()

    /** Stored by enum name. */
    var service: String?
        get() = prefs.getString("service", null)
        set(value) = prefs.edit().putString("service", value).apply()

    suspend fun search(malId: Int, episode: Int, audio: AudioChoice, service: DebridService?): EpisodeResults {
        if (!isConfigured) throw EpisodeSearchException("Sign in to MyAnimeList to play episodes")
        return client.search(malId, episode, audio, cacheHeaders(service))
    }

    suspend fun pickFile(files: List<DebridFile>, episode: Int): DebridFile? = client.pickFile(files, episode)

    private val lastPicks = java.util.concurrent.ConcurrentHashMap<Int, EpisodeSource>()

    /** The source last played for a show (kept until the app closes), so Next Episode can reuse a batch. */
    fun rememberPick(malId: Int, source: EpisodeSource) { lastPicks[malId] = source }
    fun lastPick(malId: Int): EpisodeSource? = lastPicks[malId]

    /** TorBox and Premiumize can say what's cached; the Worker uses the key for that request only. */
    private fun cacheHeaders(service: DebridService?): Map<String, String> {
        val name = when (service) {
            DebridService.TORBOX -> "torbox"
            DebridService.PREMIUMIZE -> "premiumize"
            else -> return emptyMap()
        }
        val key = debrid.get(service, "apikey") ?: return emptyMap()
        return mapOf("X-Debrid-Service" to name, "X-Debrid-Key" to key)
    }

    companion object {
        const val PREFS = "kanbu_episode_search"
        val DEFAULT_BASE_URL: String = com.ricky.kanbu.BuildConfig.SEARCH_BASE_URL.trimEnd('/')
        val DEFAULT_TOKEN: String = com.ricky.kanbu.BuildConfig.SEARCH_TOKEN
    }
}

/** Nyaa blocks Cloudflare, so the phone downloads the RSS feeds the Worker names and sends them back for ranking. */
class EpisodeSearchClient(
    private val http: OkHttpClient,
    private val json: Json,
    private val baseUrl: () -> String,
    private val token: () -> String,
    private val malToken: suspend () -> String? = { null },
) {
    /** Tries the romaji title first, then English and synonyms, until one finds something. */
    suspend fun search(malId: Int, episode: Int, audio: AudioChoice, cacheHeaders: Map<String, String> = emptyMap()): EpisodeResults {
        val quality = mapOf("audio" to audio.key)
        val plan = json.decodeFromString<FeedPlan>(call(url("anime/$malId/$episode/feeds", quality)))
        if (plan.attempts.isEmpty()) throw EpisodeSearchException("MyAnimeList has no title to search for")

        var last = RankResponse(season = plan.season)
        for (attempt in plan.attempts) {
            val feeds = download(attempt.urls)
            if (feeds.all { it.isEmpty() }) throw EpisodeSearchException("Couldn't reach Nyaa from this phone. Check your connection.")
            val body = buildJsonObject { put("feeds", JsonArray(feeds.map { JsonPrimitive(it) })) }.toString()
            val response = call(url("anime/$malId/$episode", quality + ("title" to attempt.title)), body, cacheHeaders)
            last = json.decodeFromString<RankResponse>(response)
            if (last.count > 0) break
        }
        return EpisodeResults(last.results, last.searchedTitle, last.season ?: plan.season, last.badFeeds)
    }

    /** Falls back to the only video file when the Worker can't be reached. */
    suspend fun pickFile(files: List<DebridFile>, episode: Int): DebridFile? {
        if (files.isEmpty()) return null
        val body = buildJsonObject {
            put("files", JsonArray(files.map { f -> buildJsonObject { put("name", f.name); put("size", f.size) } }))
        }.toString()
        val picked = runCatching { json.decodeFromString<PickResponse>(call(url("pick", mapOf("ep" to "$episode")), body)) }
        picked.getOrNull()?.let { return it.index?.let(files::getOrNull) }
        return files.filter { it.isVideo }.singleOrNull()
    }

    private fun url(path: String, query: Map<String, String> = emptyMap()): HttpUrl =
        "${baseUrl()}/$path".toHttpUrl().newBuilder().apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()

    private suspend fun call(url: HttpUrl, jsonBody: String? = null, headers: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val mal = malToken()
        val request = Request.Builder().url(url)
            .apply { if (mal != null) header("X-MAL-Token", mal) else if (token().isNotBlank()) header("Authorization", "Bearer ${token()}") }
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .apply { if (jsonBody != null) post(jsonBody.toRequestBody("application/json".toMediaType())) }
            .build()
        val (code, text) = try {
            http.newCall(request).execute().use { it.code to it.body?.string().orEmpty() }
        } catch (e: IOException) {
            throw EpisodeSearchException("Couldn't reach the episode search")
        }
        if (code in 200..299) return@withContext text
        val message = runCatching { json.decodeFromString<ErrorResponse>(text).error }.getOrNull()
        throw EpisodeSearchException(
            when (code) {
                401 -> message ?: "Sign in to MyAnimeList to play episodes."
                403 -> "Your debrid service rejected its key. Reconnect it in Settings."
                else -> message ?: "Episode search failed (HTTP $code)"
            },
        )
    }

    /** Nyaa sometimes drops connections or answers 429/5xx: two retries per feed, then empty (the Worker skips it). */
    private suspend fun download(urls: List<String>): List<String> = coroutineScope {
        urls.map { u -> async(Dispatchers.IO) { fetchFeed(u) } }.awaitAll()
    }

    private suspend fun fetchFeed(url: String): String {
        for (attempt in 0..2) {
            if (attempt > 0) delay(700L * attempt)
            val body = runCatching {
                http.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use {
                    if (it.isSuccessful) it.body?.string().orEmpty() else null
                }
            }.getOrNull()
            if (body != null && body.contains("<rss")) return body
        }
        return ""
    }

    private companion object {
        const val USER_AGENT = "Kanbu (Android)"
    }
}
