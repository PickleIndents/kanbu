package com.ricky.kanbu.data.anilist

import android.content.Context
import android.net.Uri
import com.ricky.kanbu.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * AniList sign-in, for syncing the list to AniList. Uses AniList's implicit grant: the app opens AniList's
 * approval page and gets a year-long token back at kanbu://anilist, with no client secret in the app.
 * One app registration (its client ID is built in) serves everyone; each person signs in with their own account.
 */
class AniListAuth(context: Context) {
    companion object {
        const val REDIRECT_URI = "kanbu://anilist"
        private const val AUTHORIZE_URL = "https://anilist.co/api/v2/oauth/authorize"
    }

    private val prefs = context.getSharedPreferences("anilist_auth", Context.MODE_PRIVATE)

    val clientId: String = BuildConfig.ANILIST_CLIENT_ID
    val isConfigured: Boolean get() = clientId.isNotBlank()

    private val _loggedIn = MutableStateFlow(token != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    /** Null when signed out or the token has run out. */
    val token: String?
        get() = prefs.getString("token", null)?.takeIf { System.currentTimeMillis() < prefs.getLong("expires_at", Long.MAX_VALUE) }

    val userId: Int get() = prefs.getInt("user_id", 0)
    val userName: String? get() = prefs.getString("user_name", null)
    val avatarUrl: String? get() = prefs.getString("avatar", null)

    fun loginUri(): Uri = Uri.parse(AUTHORIZE_URL).buildUpon()
        .appendQueryParameter("client_id", clientId)
        .appendQueryParameter("response_type", "token")
        .build()

    /** Reads kanbu://anilist#access_token=...&expires_in=... and saves the token. */
    fun handleRedirect(uri: Uri): Result<String> = runCatching {
        val params = (uri.fragment ?: uri.query ?: "").split("&").mapNotNull {
            val i = it.indexOf('=')
            if (i > 0) Uri.decode(it.substring(0, i)) to Uri.decode(it.substring(i + 1)) else null
        }.toMap()
        params["error"]?.let { error(params["error_description"] ?: "AniList sign-in was cancelled") }
        val token = params["access_token"] ?: error("AniList didn't return a sign-in")
        val expiresIn = params["expires_in"]?.toLongOrNull() ?: (365L * 24 * 3600)
        prefs.edit().putString("token", token).putLong("expires_at", System.currentTimeMillis() + expiresIn * 1000).apply()
        token
    }

    fun saveUser(viewer: AlViewer) {
        prefs.edit().putInt("user_id", viewer.id).putString("user_name", viewer.name).putString("avatar", viewer.avatar?.medium).apply()
        _loggedIn.value = true
    }

    fun logout() {
        prefs.edit().clear().apply()
        _loggedIn.value = false
    }
}
