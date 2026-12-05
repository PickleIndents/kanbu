package com.ricky.kanbu.data.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ricky.kanbu.R
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.local.LibraryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** An episode that aired for a show on the user's list. */
data class AiredEpisode(val animeId: Int, val title: String, val episode: Int, val airedAt: Long)

/**
 * "Episode N of X is out" notifications for shows the user is watching (or plans to watch).
 * Runs from the background worker: asks AniList which episodes aired since the last check.
 */
class EpisodeAlerts(context: Context, private val http: OkHttpClient, private val json: Json) {

    companion object {
        const val CHANNEL_ID = "new_episodes"
        const val EXTRA_ANIME_ID = "com.ricky.kanbu.ANIME_ID"
        private const val PREFS = "episode_alerts"
        private const val MAX_PAGES = 10
        private const val MAX_LOOKBACK_MS = 3L * 24 * 60 * 60 * 1000 // don't flood after a phone was off for weeks

        fun isEnabled(context: Context) = prefs(context).getBoolean("enabled", true)
        fun setEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("enabled", enabled).apply()
        fun permissionAsked(context: Context) = prefs(context).getBoolean("permission_asked", false)
        fun markPermissionAsked(context: Context) = prefs(context).edit().putBoolean("permission_asked", true).apply()

        /**
         * Per-show bell. Shows you're watching or planning are on by default ([onList] = true);
         * any show can be turned on (even if it's not on your list) or off.
         */
        fun isSubscribed(context: Context, malId: Int, onList: Boolean): Boolean {
            val p = prefs(context)
            val id = malId.toString()
            return id in p.getStringSet("bell_on", emptySet())!! || (onList && id !in p.getStringSet("bell_off", emptySet())!!)
        }

        fun setSubscribed(context: Context, malId: Int, subscribed: Boolean) {
            val p = prefs(context)
            val id = malId.toString()
            val on = p.getStringSet("bell_on", emptySet())!!.toMutableSet()
            val off = p.getStringSet("bell_off", emptySet())!!.toMutableSet()
            if (subscribed) { on += id; off -= id } else { off += id; on -= id }
            p.edit().putStringSet("bell_on", on).putStringSet("bell_off", off).apply()
        }

        private fun explicitlyOn(context: Context): Set<Int> =
            prefs(context).getStringSet("bell_on", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()

        /** True when Android lets the app post notifications (always below Android 13). */
        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val channel = NotificationChannel(CHANNEL_ID, "New episodes", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "When a new episode of a show you're watching is out" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    private val appContext = context.applicationContext
    private val prefs = prefs(appContext)

    /** Checks for new episodes and posts notifications. Returns how many were posted. */
    suspend fun check(library: List<LibraryEntry>): Int {
        val now = System.currentTimeMillis() / 1000
        val last = prefs.getLong("last_check", 0L)
        if (last == 0L) {
            // First run: start from now so nobody gets a pile of old episodes.
            prefs.edit().putLong("last_check", now).apply()
            return 0
        }
        if (!isEnabled(appContext)) {
            prefs.edit().putLong("last_check", now).apply()
            return 0
        }
        val byId = library.associateBy { it.animeId }
        val watchedById = library
            .filter { e ->
                val onList = e.status == ListStatus.WATCHING.key || e.status == ListStatus.PLANNED.key
                isSubscribed(appContext, e.animeId, onList)
            }
            .associate { it.animeId to it.watched }
            .toMutableMap()
        // Shows with the bell on that aren't on the list (or are completed/dropped): count from episode 0.
        explicitlyOn(appContext).forEach { id -> if (id !in watchedById) watchedById[id] = if (id in byId) byId.getValue(id).watched else 0 }
        if (watchedById.isEmpty()) {
            prefs.edit().putLong("last_check", now).apply()
            return 0
        }

        val from = maxOf(last, now - MAX_LOOKBACK_MS / 1000)
        val aired = airedBetween(from, now).filter { ep ->
            val watched = watchedById[ep.animeId] ?: return@filter false
            ep.episode > watched // already watched it: no point telling them
        }
        // One notification per show, for its newest episode.
        val newest = aired.groupBy { it.animeId }.mapNotNull { (_, eps) -> eps.maxByOrNull { it.episode } }
        if (canNotify(appContext)) newest.forEach { notify(it) }

        prefs.edit().putLong("last_check", now).apply()
        return newest.size
    }

    private suspend fun airedBetween(from: Long, to: Long): List<AiredEpisode> {
        val out = mutableListOf<AiredEpisode>()
        var page = 1
        while (page <= MAX_PAGES) {
            val query = """
                query { Page(page: $page, perPage: 50) { pageInfo { hasNextPage }
                  airingSchedules(airingAt_greater: $from, airingAt_lesser: ${to + 1}, sort: TIME) {
                    episode airingAt media { idMal isAdult title { romaji english } } } } }
            """.trimIndent()
            val result = post(query)
            result.page.airingSchedules.forEach { s ->
                val media = s.media ?: return@forEach
                val id = media.idMal ?: return@forEach
                if (!com.ricky.kanbu.data.ContentFilter.allows(media.isAdult)) return@forEach
                out += AiredEpisode(id, media.title.english ?: media.title.romaji ?: "", s.episode, s.airingAt)
            }
            if (!result.page.pageInfo.hasNextPage) break
            page++
        }
        return out
    }

    private suspend fun post(query: String): AiringPageData = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("query", JsonPrimitive(query)) }.toString()
        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .header("Accept", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw java.io.IOException("AniList returned HTTP ${r.code}")
            json.decodeFromString<AiringResponse>(text).data ?: throw java.io.IOException("AniList returned no data")
        }
    }

    private fun notify(ep: AiredEpisode) {
        val open = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
            ?.apply {
                putExtra(EXTRA_ANIME_ID, ep.animeId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            } ?: return
        val pending = PendingIntent.getActivity(
            appContext, ep.animeId, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ep.title)
            .setContentText("Episode ${ep.episode} is out")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(appContext).notify(ep.animeId, notification)
        } catch (e: SecurityException) {
            // Permission was revoked between the check and now: skip quietly.
        }
    }
}

// ---- AniList airing schedule response ----

@Serializable
private data class AiringResponse(val data: AiringPageData? = null)

@Serializable
private data class AiringPageData(@SerialName("Page") val page: AiringPage)

@Serializable
private data class AiringPage(
    val pageInfo: AiringPageInfo = AiringPageInfo(),
    val airingSchedules: List<AiringItem> = emptyList(),
)

@Serializable
private data class AiringPageInfo(val hasNextPage: Boolean = false)

@Serializable
private data class AiringItem(val episode: Int = 0, val airingAt: Long = 0, val media: AiringMedia? = null)

@Serializable
private data class AiringMedia(val idMal: Int? = null, val isAdult: Boolean = false, val title: AiringTitle = AiringTitle())

@Serializable
private data class AiringTitle(val romaji: String? = null, val english: String? = null)
