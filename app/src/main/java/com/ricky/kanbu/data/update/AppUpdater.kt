package com.ricky.kanbu.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ricky.kanbu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** A newer Kanbu release found on GitHub. */
data class AppUpdate(
    val tag: String,
    val versionName: String,
    val notes: String,
    /** Direct link to the signed APK, or null when the release has none attached. */
    val apkUrl: String?,
    /** The release page, opened when there is no APK to download. */
    val pageUrl: String,
)

/**
 * Checks GitHub Releases for a newer Kanbu and installs it.
 * Publish a release tagged like "v0.6.5" with the signed APK attached; drafts and pre-releases are ignored.
 */
class AppUpdater(context: Context, private val http: OkHttpClient, private val json: Json) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private val _pending = MutableStateFlow<AppUpdate?>(null)

    /** The newer release found by the last check and not skipped; the menu button and side menu show a dot for it. */
    val pending: StateFlow<AppUpdate?> = _pending.asStateFlow()

    @Serializable
    private data class GhRelease(
        @SerialName("tag_name") val tag: String,
        val name: String? = null,
        val body: String? = null,
        @SerialName("html_url") val htmlUrl: String,
        val assets: List<GhAsset> = emptyList(),
    )

    @Serializable
    private data class GhAsset(val name: String, @SerialName("browser_download_url") val url: String)

    /**
     * Returns a newer release, or null when up to date, skipped, checked recently, or offline.
     * [force] ignores the once-every-12-hours limit and the skipped version (for a manual "Check for updates").
     */
    suspend fun check(force: Boolean = false, minIntervalMs: Long = CHECK_INTERVAL_MS): AppUpdate? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST_CHECK, 0) < minIntervalMs) return@withContext null
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$REPO/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Kanbu-Android")
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
                val release = json.decodeFromString<GhRelease>(response.body!!.string())
                if (!isNewer(release.tag, BuildConfig.VERSION_NAME)) { _pending.value = null; return@runCatching null }
                if (!force && release.tag == prefs.getString(KEY_SKIPPED, null)) return@runCatching null
                AppUpdate(
                    tag = release.tag,
                    versionName = release.tag.removePrefix("v"),
                    notes = release.body.orEmpty().trim(),
                    apkUrl = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }?.url,
                    pageUrl = release.htmlUrl,
                ).also { _pending.value = it }
            }
        }.getOrNull()
    }

    /** Stop offering this version; a later one will still be offered. */
    fun skip(update: AppUpdate) {
        prefs.edit().putString(KEY_SKIPPED, update.tag).apply()
        if (_pending.value?.tag == update.tag) _pending.value = null
    }

    /** False until the user lets Kanbu install apps (asked once, on the first update). */
    fun canInstall(): Boolean = appContext.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the user allows Kanbu to install updates. */
    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${appContext.packageName}"))

    /** Downloads the APK into the cache, reporting progress from 0 to 1 (or -1 when the size is unknown). */
    suspend fun download(update: AppUpdate, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "Kanbu-${update.versionName}.apk")
        val request = Request.Builder().url(requireNotNull(update.apkUrl)).header("User-Agent", "Kanbu-Android").build()
        http.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Download failed (${response.code})" }
            val body = response.body!!
            val total = body.contentLength()
            body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        read += n
                        onProgress(if (total > 0) read.toFloat() / total else -1f)
                    }
                }
            }
        }
        file
    }

    /** Hands the downloaded APK to the system installer. */
    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    companion object {
        private const val REPO = "PickleIndents/kanbu"
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_SKIPPED = "skipped_tag"
        private const val CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000
        /** Set after the startup check, so it runs once per app start (the process), not on every screen rotation. */
        @Volatile var checkedThisLaunch = false

        /** "v0.6.10" vs "0.6.9": compares each number, so 10 beats 9. */
        fun isNewer(remote: String, local: String): Boolean {
            fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val r = parts(remote)
            val l = parts(local)
            for (i in 0 until maxOf(r.size, l.size)) {
                val d = r.getOrElse(i) { 0 } - l.getOrElse(i) { 0 }
                if (d != 0) return d > 0
            }
            return false
        }
    }
}
