package com.ricky.kanbu.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

@Serializable
data class SyncNote(
    @SerialName("anime_id") val animeId: Int,
    val episode: Int,
    @SerialName("anime_title") val animeTitle: String,
    val text: String,
    @SerialName("updated_at") val updatedAt: Long,
    val deleted: Boolean,
)

@Serializable
data class SyncFavorite(
    @SerialName("character_id") val characterId: Int,
    @SerialName("anime_id") val animeId: Int,
    @SerialName("anime_title") val animeTitle: String,
    val name: String,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("updated_at") val updatedAt: Long,
    val deleted: Boolean,
)

/** A show mark (see ShowMark): [kind] is "pinned", "hidden" or "dropped"; [value] is when it was set. */
@Serializable
data class SyncMark(
    @SerialName("anime_id") val animeId: Int,
    val kind: String,
    val value: Long,
    @SerialName("anime_title") val animeTitle: String = "",
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("updated_at") val updatedAt: Long,
    val deleted: Boolean,
)

@Serializable
data class MarksPullResponse(
    val cursor: Long = 0,
    @SerialName("has_more") val hasMore: Boolean = false,
    val marks: List<SyncMark> = emptyList(),
)

@Serializable
data class MarksPushRequest(val marks: List<SyncMark>)

@Serializable
data class SignInRequest(
    @SerialName("mal_access_token") val malAccessToken: String,
    @SerialName("device_name") val deviceName: String,
)

@Serializable
data class SignInResponse(val token: String, val user: SyncUser = SyncUser())

@Serializable
data class SyncUser(val name: String = "")

@Serializable
data class PullResponse(
    val cursor: Long = 0,
    @SerialName("has_more") val hasMore: Boolean = false,
    val notes: List<SyncNote> = emptyList(),
    val favorites: List<SyncFavorite> = emptyList(),
)

@Serializable
data class PushRequest(val notes: List<SyncNote>, val favorites: List<SyncFavorite>)

@Serializable
data class PushResponse(val applied: Int = 0, val cursor: Long = 0)

@Serializable
data class TopResponse(val characters: List<TopCharacter> = emptyList())

@Serializable
data class TopCharacter(
    @SerialName("character_id") val characterId: Int,
    val name: String = "",
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("anime_id") val animeId: Int = 0,
    @SerialName("anime_title") val animeTitle: String = "",
    @SerialName("favorited_by") val favoritedBy: Int = 0,
)

@Serializable
private data class ErrorBody(val error: String = "")

/** [code] is the HTTP status; 0 means the server couldn't be reached. */
class SyncHttpException(val code: Int, message: String) : Exception(message)

/** Client for the kanbu-sync Worker (Cloudflare Worker + D1). */
class SyncApi(private val http: OkHttpClient, private val json: Json, private val baseUrl: String) {

    private val jsonType = "application/json".toMediaType()

    suspend fun signIn(malAccessToken: String, deviceName: String): SignInResponse =
        json.decodeFromString(call("POST", "/v1/auth/mal", null, json.encodeToString(SignInRequest(malAccessToken, deviceName.take(80)))))

    suspend fun signOut(token: String) {
        call("POST", "/v1/auth/logout", token, "{}")
    }

    suspend fun pull(token: String, since: Long): PullResponse =
        json.decodeFromString(call("GET", "/v1/sync?since=$since", token))

    suspend fun push(token: String, notes: List<SyncNote>, favorites: List<SyncFavorite>): PushResponse =
        json.decodeFromString(call("POST", "/v1/sync", token, json.encodeToString(PushRequest(notes, favorites))))

    /** Show marks changed since [since]. A server without marks answers 404. */
    suspend fun pullMarks(token: String, since: Long): MarksPullResponse =
        json.decodeFromString(call("GET", "/v1/marks?since=$since", token))

    suspend fun pushMarks(token: String, marks: List<SyncMark>): PushResponse =
        json.decodeFromString(call("POST", "/v1/marks", token, json.encodeToString(MarksPushRequest(marks))))

    /** The server's JSON export of the user's data. */
    suspend fun export(token: String): String = call("GET", "/v1/export", token)

    suspend fun deleteAccount(token: String) {
        call("DELETE", "/v1/account", token)
    }

    suspend fun topFavorites(token: String, limit: Int = 25): List<TopCharacter> =
        json.decodeFromString<TopResponse>(call("GET", "/v1/favorites/top?limit=$limit", token)).characters

    suspend fun health(): Boolean = runCatching { call("GET", "/v1/health", null).contains("\"ok\":true") }.getOrDefault(false)

    private suspend fun call(method: String, path: String, token: String?, body: String? = null): String =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(baseUrl.trimEnd('/') + path).header("Accept", "application/json")
            if (token != null) builder.header("Authorization", "Bearer $token")
            builder.method(method, body?.toRequestBody(jsonType))
            try {
                http.newCall(builder.build()).execute().use { r ->
                    val text = r.body?.string().orEmpty()
                    if (r.isSuccessful) return@withContext text
                    val message = runCatching { json.decodeFromString<ErrorBody>(text).error }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: "Sync server returned HTTP ${r.code}"
                    throw SyncHttpException(r.code, message)
                }
            } catch (e: IOException) {
                throw SyncHttpException(0, "Couldn't reach the sync server")
            }
        }
}
