package com.ricky.kanbu.data.blog

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** One post on the in-app blog. [date] is YYYY-MM-DD; [tag] is a short label such as "Update" or "News". */
@Serializable
data class BlogPost(
    val id: String,
    val date: String,
    val title: String,
    val body: String,
    val tag: String = "",
    val link: String? = null,
)

@Serializable
private data class BlogFeed(val posts: List<BlogPost> = emptyList())

/**
 * The in-app blog. Posts live in blog/posts.json in the app's GitHub repo, so publishing one is a
 * commit to main; the app fetches the file and keeps the last copy for when it's offline.
 */
class Blog(context: Context, private val http: OkHttpClient, private val json: Json) {
    private val cacheFile = File(context.filesDir, "blog_posts.json")
    private val prefs = context.getSharedPreferences("blog", Context.MODE_PRIVATE)
    private val _unread = MutableStateFlow(false)

    /** True when there's a post newer than the newest one seen on the blog page; the side menu shows a dot. */
    val unread: StateFlow<Boolean> = _unread.asStateFlow()

    /** Newest first. Falls back to the saved copy, and throws only if there's neither. */
    suspend fun posts(): List<BlogPost> = withContext(Dispatchers.IO) {
        val text = SOURCES.firstNotNullOfOrNull { url -> fetch(url) }
        if (text != null && parse(text) != null) cacheFile.writeText(text)
        val saved = (text ?: cacheFile.takeIf { it.exists() }?.readText())?.let(::parse)
        saved ?: throw java.io.IOException("Couldn't load the blog")
        _unread.value = saved.firstOrNull()?.let { it.id != prefs.getString(SEEN, null) } ?: false
        saved
    }

    fun markSeen(posts: List<BlogPost>) {
        posts.firstOrNull()?.let { prefs.edit().putString(SEEN, it.id).apply() }
        _unread.value = false
    }

    private fun parse(text: String): List<BlogPost>? =
        runCatching { json.decodeFromString<BlogFeed>(text).posts.sortedByDescending { it.date } }.getOrNull()

    private fun fetch(url: String): String? = runCatching {
        http.newCall(Request.Builder().url(url).build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
    }.getOrNull()

    private companion object {
        const val SEEN = "newest_seen"
        // GitHub first (updates within minutes), jsDelivr's mirror if GitHub can't be reached.
        val SOURCES = listOf(
            "https://raw.githubusercontent.com/PickleIndents/kanbu/main/blog/posts.json",
            "https://cdn.jsdelivr.net/gh/PickleIndents/kanbu@main/blog/posts.json",
        )
    }
}
