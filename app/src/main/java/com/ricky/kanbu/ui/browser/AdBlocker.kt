package com.ricky.kanbu.ui.browser

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Host-based ad blocking for the in-app browser: a bundled list of ad, popunder and tracker
 * domains, merged with HaGeZi's Multi list (~180k domains), refreshed weekly in the background.
 */
object AdBlocker {
    private val REMOTE_LISTS = listOf(
        "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/wildcard/multi-onlydomains.txt",
        "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/multi-onlydomains.txt",
    )
    private const val CACHE_FILE = "adblock_hagezi_multi.txt"
    private const val REFRESH_MS = 7L * 24 * 60 * 60 * 1000
    private val domain = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")

    @Volatile private var hosts: Set<String> = emptySet()
    private val started = AtomicBoolean(false)

    /** How many ad hosts are blocked right now. */
    val ruleCount: Int get() = hosts.size

    fun init(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val app = context.applicationContext
        thread(name = "adblock-load", isDaemon = true) {
            val bundled = runCatching { app.assets.open("adblock_hosts.txt").bufferedReader().use { parse(it.readLines()) } }.getOrDefault(emptySet())
            File(app.filesDir, "adblock_remote_hosts.txt").delete()  // the old, smaller list
            val cache = File(app.filesDir, CACHE_FILE)
            val cached = runCatching { parse(cache.readLines()) }.getOrDefault(emptySet())
            hosts = bundled + cached
            if (!cache.exists() || System.currentTimeMillis() - cache.lastModified() > REFRESH_MS) refresh(cache, bundled)
        }
    }

    private fun refresh(cache: File, bundled: Set<String>) = runCatching {
        val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
        for (url in REMOTE_LISTS) {
            val body = runCatching {
                client.newCall(Request.Builder().url(url).build()).execute().use { if (it.isSuccessful) it.body?.string() else null }
            }.getOrNull() ?: continue
            val remote = parse(body.lines())
            if (remote.size < 10_000) continue  // an error page, not the list
            cache.writeText(remote.joinToString("\n"))
            hosts = bundled + remote
            return@runCatching
        }
    }

    /** Accepts plain domains and hosts-file lines ("0.0.0.0 ads.example.com"); skips comments. */
    private fun parse(lines: List<String>): Set<String> {
        val out = HashSet<String>(lines.size * 4 / 3 + 16)
        for (raw in lines) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val host = line.substringAfterLast(' ').substringAfterLast('\t').lowercase()
            if (host != "localhost" && domain.matches(host)) out.add(host)
        }
        return out
    }

    /** True when the host or any parent domain (above the TLD) is on the list. */
    fun isBlocked(host: String?): Boolean {
        var h = host?.lowercase()?.trimEnd('.') ?: return false
        val set = hosts
        while (h.contains('.')) {
            if (h in set) return true
            h = h.substringAfter('.')
        }
        return false
    }

    /** Rough registrable domain ("www.foo.co.uk" -> "foo.co.uk"), for telling same-site popups from ads. */
    fun site(host: String?): String {
        val labels = host?.lowercase()?.trimEnd('.')?.split('.') ?: return ""
        if (labels.size <= 2) return labels.joinToString(".")
        val twoPartTld = labels.last().length == 2 && labels[labels.size - 2].length <= 3
        return labels.takeLast(if (twoPartTld) 3 else 2).joinToString(".")
    }
}
