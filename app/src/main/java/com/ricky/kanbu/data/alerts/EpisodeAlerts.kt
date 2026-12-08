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

data class AiredEpisode(val animeId: Int, val title: String, val episode: Int, val airedAt: Long)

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

        /** Per-show bell: on by default for shows being watched or planned; any show can be toggled. */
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

        /** Always true below Android 13. */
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

        /** How far ahead airing-time alarms are set: past the next 3-hourly check, with room for Android delaying it. */
        private const val SCHEDULE_AHEAD_S = 8L * 60 * 60

        private fun key(ep: AiredEpisode) = "${ep.animeId}:${ep.episode}"

        fun alreadyNotified(context: Context, ep: AiredEpisode) = key(ep) in prefs(context).getStringSet("notified", emptySet())!!

        /** Posts the "Episode N is out" notification, once per episode (the alarm and the check share this). */
        fun post(context: Context, ep: AiredEpisode) {
            val app = context.applicationContext
            if (alreadyNotified(app, ep) || !canNotify(app)) return
            val open = app.packageManager.getLaunchIntentForPackage(app.packageName)
                ?.apply {
                    putExtra(EXTRA_ANIME_ID, ep.animeId)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                } ?: return
            val pending = PendingIntent.getActivity(
                app, ep.animeId, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(ep.title)
                .setContentText("Episode ${ep.episode} is out")
                .setWhen(ep.airedAt * 1000)
                .setShowWhen(true)
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            try {
                NotificationManagerCompat.from(app).notify(ep.animeId, notification)
            } catch (e: SecurityException) {
                return // Permission was revoked between the check and now: skip quietly.
            }
            // Remember it (the newest 300), so neither the alarm nor the check repeats it.
            val p = prefs(app)
            val done = (p.getStringSet("notified", emptySet())!! + key(ep)).toList().takeLast(300).toSet()
            p.edit().putStringSet("notified", done).apply()
        }
    }

    private val appContext = context.applicationContext
    private val prefs = prefs(appContext)

    /** Returns how many notifications were posted. */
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
        val watchedById = watchedBySubscribed(library)
        if (watchedById.isEmpty()) {
            prefs.edit().putLong("last_check", now).apply()
            return 0
        }

        val from = maxOf(last, now - MAX_LOOKBACK_MS / 1000)
        val aired = airedBetween(from, now).filter { ep ->
            val watched = watchedById[ep.animeId] ?: return@filter false
            ep.episode > watched
        }
        // Episodes whose airing-time alarm already went off aren't announced twice.
        val newest = aired.groupBy { it.animeId }.mapNotNull { (_, eps) -> eps.maxByOrNull { it.episode } }
            .filterNot { alreadyNotified(appContext, it) }
        if (canNotify(appContext)) newest.forEach { post(appContext, it) }

        prefs.edit().putLong("last_check", now).apply()
        return newest.size
    }

    /** Subscribed shows (bell on, or watching/planned by default) and how many episodes of each are watched. */
    private fun watchedBySubscribed(library: List<LibraryEntry>): Map<Int, Int> {
        val byId = library.associateBy { it.animeId }
        val watchedById = library
            .filter { e ->
                val onList = e.status == ListStatus.WATCHING.key || e.status == ListStatus.PLANNED.key
                isSubscribed(appContext, e.animeId, onList)
            }
            .associate { it.animeId to it.watched }
            .toMutableMap()
        // Bell-on shows not on the list (or completed/dropped) count from episode 0.
        explicitlyOn(appContext).forEach { id -> if (id !in watchedById) watchedById[id] = if (id in byId) byId.getValue(id).watched else 0 }
        return watchedById
    }

    /**
     * Sets an alarm at the airing time of every subscribed episode in the next [SCHEDULE_AHEAD_S], so its
     * notification comes when it airs rather than at the next 3-hourly check. Runs with each check.
     */
    suspend fun scheduleUpcoming(library: List<LibraryEntry>): Int {
        if (!isEnabled(appContext)) return 0
        val watchedById = watchedBySubscribed(library)
        if (watchedById.isEmpty()) return 0
        val now = System.currentTimeMillis() / 1000
        val upcoming = airedBetween(now, now + SCHEDULE_AHEAD_S).filter { ep ->
            val watched = watchedById[ep.animeId] ?: return@filter false
            ep.episode > watched
        }
        upcoming.forEach { EpisodeAlarm.schedule(appContext, it) }
        return upcoming.size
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

}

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
