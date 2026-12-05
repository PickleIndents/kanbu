package com.ricky.kanbu.data.subs

import android.content.Context
import com.ricky.kanbu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder

/** One subtitle file OpenSubtitles found. */
data class SubtitleResult(val fileId: Long, val name: String, val fileName: String?, val language: String, val downloads: Int, val hearingImpaired: Boolean)

class OpenSubtitlesException(message: String) : Exception(message)

@Serializable private data class OsFile(@SerialName("file_id") val fileId: Long = 0, @SerialName("file_name") val fileName: String? = null)
@Serializable private data class OsAttributes(
    val language: String? = null,
    @SerialName("download_count") val downloads: Int = 0,
    val release: String? = null,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
    val files: List<OsFile> = emptyList(),
)
@Serializable private data class OsItem(val attributes: OsAttributes = OsAttributes())
@Serializable private data class OsSearch(val data: List<OsItem> = emptyList())
@Serializable private data class OsDownload(val link: String? = null, val message: String? = null)
@Serializable private data class OsLogin(val token: String? = null, val message: String? = null)
@Serializable private data class OsError(val message: String? = null, val errors: List<String>? = null)

/**
 * OpenSubtitles.com REST API v1. Needs the user's own API key (free consumer key from their site);
 * a login is optional and raises the daily download quota. Kept in private storage, out of backups.
 */
class OpenSubtitles(context: Context, private val http: OkHttpClient, private val json: Json) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("api_key", null) ?: BuildConfig.OPENSUBTITLES_API_KEY
        set(value) = prefs.edit().putString("api_key", value.trim().ifBlank { null }).apply()
    var username: String
        get() = prefs.getString("username", null).orEmpty()
        set(value) = prefs.edit().putString("username", value.trim().ifBlank { null }).remove("token").apply()
    var password: String
        get() = prefs.getString("password", null).orEmpty()
        set(value) = prefs.edit().putString("password", value.ifBlank { null }).remove("token").apply()

    val isConfigured: Boolean get() = apiKey.isNotBlank()

    /** Subtitles for [query] (a show title) and [episode], most downloaded first. */
    suspend fun search(query: String, episode: Int?, language: String = "en"): List<SubtitleResult> {
        if (!isConfigured) throw OpenSubtitlesException("Add your OpenSubtitles API key in Settings → Debrid services")
        // The API redirects any URL whose parameters aren't lowercase and in alphabetical order.
        val params = buildList {
            if (episode != null) add("episode_number" to "$episode")
            add("languages" to language.lowercase())
            add("query" to query.lowercase())
        }.sortedBy { it.first }.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val body = call(Request.Builder().url("$BASE/subtitles?$params"))
        return json.decodeFromString<OsSearch>(body).data.flatMap { item ->
            val a = item.attributes
            a.files.map { f ->
                SubtitleResult(f.fileId, a.release?.takeIf { it.isNotBlank() } ?: f.fileName ?: "Subtitle", f.fileName, a.language ?: language, a.downloads, a.hearingImpaired)
            }
        }.sortedByDescending { it.downloads }
    }

    /** A temporary link to the subtitle file. Each call counts against the daily download quota. */
    suspend fun downloadLink(fileId: Long): String {
        val payload = buildJsonObject { put("file_id", fileId) }.toString()
        val body = call(Request.Builder().url("$BASE/download").post(payload.toRequestBody(JSON)), withLogin = true)
        val d = json.decodeFromString<OsDownload>(body)
        return d.link ?: throw OpenSubtitlesException(d.message ?: "OpenSubtitles didn't give a download link")
    }

    private suspend fun token(): String? {
        prefs.getString("token", null)?.let { return it }
        if (username.isBlank() || password.isBlank()) return null
        val payload = buildJsonObject { put("username", username); put("password", password) }.toString()
        val body = call(Request.Builder().url("$BASE/login").post(payload.toRequestBody(JSON)))
        val t = json.decodeFromString<OsLogin>(body).token ?: throw OpenSubtitlesException("OpenSubtitles login failed")
        prefs.edit().putString("token", t).apply()
        return t
    }

    private suspend fun call(builder: Request.Builder, withLogin: Boolean = false): String {
        val auth = if (withLogin) token() else null
        val request = builder
            .header("Api-Key", apiKey)
            .header("User-Agent", "Kanbu v${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/json")
            .apply { if (auth != null) header("Authorization", "Bearer $auth") }
            .build()
        val (code, text) = withContext(Dispatchers.IO) {
            try {
                http.newCall(request).execute().use { it.code to it.body?.string().orEmpty() }
            } catch (e: IOException) {
                throw OpenSubtitlesException("Couldn't reach OpenSubtitles")
            }
        }
        if (code in 200..299) return text
        if (code == 401 && auth != null) prefs.edit().remove("token").apply()
        val err = runCatching { json.decodeFromString<OsError>(text) }.getOrNull()
        throw OpenSubtitlesException(err?.message ?: err?.errors?.firstOrNull() ?: "OpenSubtitles returned HTTP $code")
    }

    companion object {
        const val PREFS = "kanbu_opensubtitles"
        private const val BASE = "https://api.opensubtitles.com/api/v1"
        private val JSON = "application/json".toMediaType()
    }
}
