package com.ricky.kanbu.data

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Saved answers from AniList / Jikan / MAL, so screens open instantly and work offline.
 *
 * Two layers: a small in-memory LRU for scrolling back and forth, and one JSON file per answer in
 * cacheDir/api (Android may clear it when storage is low; that only costs a re-fetch).
 * A fresh answer (younger than its time limit) is used as is. An older one is refetched; if the
 * network fails, the old one is shown instead of an error and [offline] turns on.
 */
class ApiCache(cacheRoot: File, private val json: Json) {

    private val dir = File(cacheRoot, "api").apply { mkdirs() }
    private val memory = LruCache<String, Pair<Long, Any>>(200)

    private val _offline = MutableStateFlow(false)
    /** True while the last answer came from the saved copy because the network failed. */
    val offline: StateFlow<Boolean> = _offline.asStateFlow()

    suspend fun <T> get(key: String, ttlMs: Long, serializer: KSerializer<T>, fetch: suspend () -> T): T {
        // 18+ setting is part of the key so hidden shows never come back from an old answer.
        val fullKey = "$key|adult=${ContentFilter.showAdult}"
        val now = System.currentTimeMillis()

        @Suppress("UNCHECKED_CAST")
        memory.get(fullKey)?.let { (at, value) -> if (now - at < ttlMs) return value as T }

        val file = File(dir, hash(fullKey))
        val saved: Pair<Long, T>? = withContext(Dispatchers.IO) {
            if (!file.exists()) null
            else runCatching { file.lastModified() to json.decodeFromString(serializer, file.readText()) }.getOrNull()
        }
        if (saved != null && now - saved.first < ttlMs) {
            memory.put(fullKey, saved.first to (saved.second as Any))
            return saved.second
        }

        return try {
            val fresh = fetch()
            _offline.value = false
            memory.put(fullKey, now to (fresh as Any))
            withContext(Dispatchers.IO) { runCatching { file.writeText(json.encodeToString(serializer, fresh)) } }
            fresh
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (saved == null) throw e
            _offline.value = true
            saved.second
        }
    }

    /** Bytes used on disk by saved answers. */
    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { dir.listFiles()?.sumOf { it.length() } ?: 0L }

    suspend fun clear() = withContext(Dispatchers.IO) {
        memory.evictAll()
        dir.listFiles()?.forEach { it.delete() }
        Unit
    }

    /** Keeps the folder under [maxBytes] by dropping the oldest answers, and drops anything over a month old. */
    suspend fun trim(maxBytes: Long = 50L * 1024 * 1024) = withContext(Dispatchers.IO) {
        val monthAgo = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return@withContext
        var total = 0L
        for (f in files) {
            total += f.length()
            if (total > maxBytes || f.lastModified() < monthAgo) f.delete()
        }
    }

    private fun hash(key: String): String =
        MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".json"

    companion object {
        const val MIN = 60_000L
        const val HOUR = 60 * MIN
        const val DAY = 24 * HOUR
    }
}
