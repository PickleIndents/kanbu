package com.ricky.kanbu.data.mal

import android.content.Context
import android.net.Uri
import com.ricky.kanbu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.SecureRandom

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long,
)

@Serializable
data class MalUser(val id: Int = 0, val name: String = "", val picture: String? = null)

@Serializable
data class MalListPage(val data: List<MalListItem> = emptyList(), val paging: MalPaging? = null)

@Serializable
data class MalPaging(val next: String? = null)

@Serializable
data class MalListItem(
    val node: MalNode,
    @SerialName("list_status") val listStatus: MalListStatus,
)

@Serializable
data class MalNode(
    val id: Int,
    val title: String = "",
    @SerialName("alternative_titles") val alternativeTitles: MalAltTitles? = null,
    @SerialName("main_picture") val mainPicture: MalPicture? = null,
    @SerialName("num_episodes") val numEpisodes: Int = 0,
    @SerialName("media_type") val mediaType: String? = null,
    val status: String? = null,
)

@Serializable
data class MalPicture(val medium: String? = null, val large: String? = null)

@Serializable
data class MalListStatus(
    val status: String = "plan_to_watch",
    val score: Int = 0,
    @SerialName("num_episodes_watched") val watched: Int = 0,
    /** When this show was last changed on the list, anywhere (ISO 8601, e.g. 2026-12-06T18:20:11+00:00). */
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    /** [updatedAt] in epoch milliseconds, or null if MAL didn't send one. */
    val updatedAtMillis: Long?
        get() = updatedAt?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
}

open class MalException(message: String) : Exception(message)

/** PKCE with the "plain" challenge (the only kind MAL supports). Register as "Android" with redirect kanbu://oauth; Client ID goes in local.properties. */
class MalAuth(context: Context, private val http: OkHttpClient, private val json: Json) {

    companion object {
        const val REDIRECT_URI = "kanbu://oauth"
        private const val AUTHORIZE_URL = "https://myanimelist.net/v1/oauth2/authorize"
        private const val TOKEN_URL = "https://myanimelist.net/v1/oauth2/token"
    }

    private val prefs = context.getSharedPreferences("mal_auth", Context.MODE_PRIVATE)
    private val refreshLock = Mutex()

    val clientId: String = BuildConfig.MAL_CLIENT_ID
    val isConfigured: Boolean get() = clientId.isNotBlank()

    private val _loggedIn = MutableStateFlow(prefs.getString("access", null) != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    var username: String?
        get() = prefs.getString("username", null)
        set(value) = prefs.edit().putString("username", value).apply()

    /** Saved for the side menu; cleared on sign-out. */
    var avatarUrl: String?
        get() = prefs.getString("avatar_url", null)
        set(value) = prefs.edit().putString("avatar_url", value).apply()

    /** Remembers the PKCE verifier for [handleRedirect]. */
    fun startLogin(): Uri {
        val verifier = randomString(96)
        val state = randomString(24)
        prefs.edit().putString("pkce_verifier", verifier).putString("pkce_state", state).apply()
        return Uri.parse(AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("code_challenge", verifier)
            .appendQueryParameter("code_challenge_method", "plain")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("state", state)
            .build()
    }

    /** Called with kanbu://oauth?code=...&state=... after the user approves. */
    suspend fun handleRedirect(uri: Uri): Result<Unit> = runCatching {
        uri.getQueryParameter("error")?.let { throw MalException("Sign-in was cancelled ($it)") }
        val code = uri.getQueryParameter("code") ?: throw MalException("MyAnimeList didn't return a code")
        val expectedState = prefs.getString("pkce_state", null)
        if (expectedState == null || uri.getQueryParameter("state") != expectedState) {
            throw MalException("Sign-in check failed. Try again.")
        }
        val verifier = prefs.getString("pkce_verifier", null) ?: throw MalException("Sign-in expired. Try again.")
        requestToken(
            FormBody.Builder()
                .add("client_id", clientId)
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("code_verifier", verifier)
                .add("redirect_uri", REDIRECT_URI)
                .build()
        )
        prefs.edit().remove("pkce_verifier").remove("pkce_state").apply()
    }

    /** Refreshed if about to expire; null when signed out. */
    suspend fun accessToken(): String? {
        val token = prefs.getString("access", null) ?: return null
        val expiresAt = prefs.getLong("expires_at", 0L)
        return if (System.currentTimeMillis() < expiresAt - 60_000) token else refresh()
    }

    suspend fun refresh(): String? = refreshLock.withLock {
        val refreshToken = prefs.getString("refresh", null) ?: return@withLock null
        try {
            requestToken(
                FormBody.Builder()
                    .add("client_id", clientId)
                    .add("grant_type", "refresh_token")
                    .add("refresh_token", refreshToken)
                    .build()
            )
            prefs.getString("access", null)
        } catch (e: MalSignInRejected) {
            logout() // MAL rejected the refresh token: the user has to sign in again
            null
        } catch (e: MalException) {
            null // MAL down or rate-limiting: stay signed in and try again next time
        }
    }

    fun logout() {
        prefs.edit().clear().apply()
        _loggedIn.value = false
    }

    private suspend fun requestToken(form: FormBody) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(TOKEN_URL).post(form).build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            // 400/401 mean the token itself was refused; anything else is a temporary problem.
            if (response.code == 400 || response.code == 401) throw MalSignInRejected("MyAnimeList sign-in expired (HTTP ${response.code})")
            if (!response.isSuccessful) throw MalException("MyAnimeList sign-in failed (HTTP ${response.code})")
            val token = json.decodeFromString<TokenResponse>(body)
            prefs.edit()
                .putString("access", token.accessToken)
                .putString("refresh", token.refreshToken)
                .putLong("expires_at", System.currentTimeMillis() + token.expiresIn * 1000)
                .apply()
            _loggedIn.value = true
        }
    }

    private fun randomString(length: Int): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        val random = SecureRandom()
        return buildString(length) { repeat(length) { append(chars[random.nextInt(chars.length)]) } }
    }
}

class MalApi(private val http: OkHttpClient, private val json: Json, private val auth: MalAuth) {

    private val base = "https://api.myanimelist.net/v2"

    suspend fun me(): MalUser = json.decodeFromString(call(Request.Builder().url("$base/users/@me")))

    suspend fun myList(): List<MalListItem> {
        val items = mutableListOf<MalListItem>()
        var url: String? = "$base/users/@me/animelist?fields=list_status,num_episodes,media_type,status,alternative_titles&limit=1000&nsfw=true"
        while (url != null) {
            val page = json.decodeFromString<MalListPage>(call(Request.Builder().url(url)))
            items += page.data
            url = page.paging?.next
        }
        return items
    }

    suspend fun updateStatus(animeId: Int, status: String, watched: Int, score: Int) {
        val form = FormBody.Builder()
            .add("status", status)
            .add("num_watched_episodes", watched.toString())
            .add("score", score.toString())
            .build()
        call(Request.Builder().url("$base/anime/$animeId/my_list_status").patch(form))
    }

    suspend fun delete(animeId: Int) {
        call(Request.Builder().url("$base/anime/$animeId/my_list_status").delete(), allowNotFound = true)
    }

    private suspend fun call(builder: Request.Builder, allowNotFound: Boolean = false): String =
        withContext(Dispatchers.IO) {
            var token = auth.accessToken() ?: throw MalException("Sign in to MyAnimeList first")
            for (attempt in 0 until 2) {
                val request = builder.header("Authorization", "Bearer $token").build()
                val result = try {
                    http.newCall(request).execute().use { r -> r.code to r.body?.string().orEmpty() }
                } catch (e: IOException) {
                    throw MalException("Couldn't reach MyAnimeList")
                }
                val (code, body) = result
                when {
                    code in 200..299 -> return@withContext body
                    code == 404 && allowNotFound -> return@withContext body
                    code == 401 && attempt == 0 -> token = auth.refresh() ?: throw MalException("Your MyAnimeList session expired. Sign in again.")
                    else -> throw MalException("MyAnimeList returned HTTP $code")
                }
            }
            throw MalException("MyAnimeList request failed")
        }
}

/** MyAnimeList refused the sign-in itself (expired or revoked), as opposed to being unreachable. */
class MalSignInRejected(message: String) : MalException(message)
