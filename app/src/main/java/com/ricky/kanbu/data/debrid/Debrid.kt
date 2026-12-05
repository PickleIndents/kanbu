package com.ricky.kanbu.data.debrid

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/** The debrid services Kanbu can sign in to. */
enum class DebridService(
    val label: String,
    /** How you sign in: a code shown in Kanbu that you approve on the site, or an API key you paste. */
    val usesCode: Boolean,
    /** Where to get the API key, for the services that use one. */
    val keyPage: String? = null,
) {
    REAL_DEBRID("Real-Debrid", usesCode = true),
    ALLDEBRID("AllDebrid", usesCode = true),
    PREMIUMIZE("Premiumize", usesCode = false, keyPage = "https://www.premiumize.me/account"),
    TORBOX("TorBox", usesCode = false, keyPage = "https://torbox.app/settings"),
}

/** Who is signed in, and until when their premium runs (epoch seconds), when the service says. */
data class DebridUser(val name: String, val premium: Boolean, val premiumUntil: Long? = null)

/** A torrent / transfer / web download in your debrid account. */
data class DebridItem(
    val id: String,
    val name: String,
    val size: Long,
    /** 0..1 */
    val progress: Float,
    val status: String,
    val ready: Boolean,
    /** Service-specific extra (Premiumize folder id, TorBox "torrent"/"webdl"). */
    val extra: String? = null,
)

/** One file inside an item, or a direct link the service unlocked. [ref] is what [DebridClient.streamUrl] needs. */
data class DebridFile(val name: String, val size: Long, val ref: String) {
    val isVideo: Boolean get() = name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS
}

val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "avi", "webm", "m4v", "mov", "ts", "m2ts", "wmv", "flv")

/** What adding a link did: queued in your account, or (for a hoster link) unlocked straight away. */
sealed interface AddResult {
    data class Added(val name: String) : AddResult
    data class Unlocked(val files: List<DebridFile>) : AddResult
}

/** A torrent made ready to play: its files, or how far the service has got downloading it. */
sealed interface Prepared {
    data class Ready(val files: List<DebridFile>) : Prepared
    /** Not cached: the service is downloading it. [progress] is 0..1. */
    data class Pending(val status: String, val progress: Float) : Prepared
}

/** The code you approve on the service's site while Kanbu waits ("device" sign-in). */
data class DeviceCode(val userCode: String, val verifyUrl: String, val intervalSeconds: Int, val expiresInSeconds: Int, val state: Map<String, String>)

class DebridException(message: String) : Exception(message)

/** What every service client offers. */
interface DebridClient {
    val service: DebridService
    suspend fun user(): DebridUser
    suspend fun items(): List<DebridItem>
    suspend fun files(item: DebridItem): List<DebridFile>
    /** A direct URL the player can stream. */
    suspend fun streamUrl(file: DebridFile): String
    /** Adds a magnet link, or unlocks a hoster link. */
    suspend fun add(link: String): AddResult
    suspend fun delete(item: DebridItem)
    /**
     * Adds a torrent (or finds it already in your account), waits a few seconds for cached ones,
     * and returns its files once the service has them.
     */
    suspend fun prepare(magnet: String, infoHash: String): Prepared
}

/**
 * Keeps each service's credentials (in private app storage, left out of backups) and hands out
 * clients for the services you've signed in to.
 */
class DebridManager(context: Context, private val http: OkHttpClient, private val json: Json) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _connected = MutableStateFlow(DebridService.entries.filter { isSignedIn(it) })
    /** Services with saved credentials, in menu order. */
    val connected: StateFlow<List<DebridService>> = _connected.asStateFlow()

    private fun key(service: DebridService, name: String) = "${service.name}.$name"
    internal fun get(service: DebridService, name: String): String? = prefs.getString(key(service, name), null)
    internal fun put(service: DebridService, values: Map<String, String?>) {
        prefs.edit().apply { values.forEach { (k, v) -> if (v == null) remove(key(service, k)) else putString(key(service, k), v) } }.apply()
    }

    private fun isSignedIn(service: DebridService) = when (service) {
        DebridService.REAL_DEBRID -> get(service, "refresh_token") != null
        else -> get(service, "apikey") != null
    }

    private fun refresh() { _connected.value = DebridService.entries.filter { isSignedIn(it) } }

    fun client(service: DebridService): DebridClient = when (service) {
        DebridService.REAL_DEBRID -> RealDebridClient(http, json, this)
        DebridService.ALLDEBRID -> AllDebridClient(http, json, get(service, "apikey").orEmpty())
        DebridService.PREMIUMIZE -> PremiumizeClient(http, json, get(service, "apikey").orEmpty())
        DebridService.TORBOX -> TorBoxClient(http, json, get(service, "apikey").orEmpty())
    }

    // ---- Sign-in ----

    /** Starts a code sign-in (Real-Debrid, AllDebrid). */
    suspend fun startCode(service: DebridService): DeviceCode = when (service) {
        DebridService.REAL_DEBRID -> RealDebridClient.deviceCode(http, json)
        DebridService.ALLDEBRID -> AllDebridClient.pin(http, json)
        else -> throw DebridException("${service.label} signs in with an API key")
    }

    /** Checks once whether you've approved the code; true once signed in. */
    suspend fun pollCode(service: DebridService, code: DeviceCode): Boolean {
        val creds = when (service) {
            DebridService.REAL_DEBRID -> RealDebridClient.poll(http, json, code)
            DebridService.ALLDEBRID -> AllDebridClient.poll(http, json, code)
            else -> null
        } ?: return false
        put(service, creds)
        refresh()
        return true
    }

    /** Saves a pasted API key after checking it works (Premiumize, TorBox). */
    suspend fun signInWithKey(service: DebridService, apiKey: String): DebridUser {
        val key = apiKey.trim()
        val user = when (service) {
            DebridService.PREMIUMIZE -> PremiumizeClient(http, json, key).user()
            DebridService.TORBOX -> TorBoxClient(http, json, key).user()
            DebridService.ALLDEBRID -> AllDebridClient(http, json, key).user()
            DebridService.REAL_DEBRID -> throw DebridException("Real-Debrid signs in with a code")
        }
        put(service, mapOf("apikey" to key))
        refresh()
        return user
    }

    fun signOut(service: DebridService) {
        prefs.edit().apply { prefs.all.keys.filter { it.startsWith(service.name + ".") }.forEach { remove(it) } }.apply()
        refresh()
    }

    companion object {
        const val PREFS = "kanbu_debrid"
    }
}

/** 1536000000 -> "1.4 GB" */
fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> ""
    bytes < 1024L * 1024 -> "%.0f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.0f MB".format(bytes / (1024.0 * 1024))
    else -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
}
