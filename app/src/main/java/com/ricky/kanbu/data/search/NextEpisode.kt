package com.ricky.kanbu.data.search

import com.ricky.kanbu.data.Catalog
import com.ricky.kanbu.data.debrid.DebridManager
import com.ricky.kanbu.data.debrid.Prepared

class NextEpisodeException(message: String) : Exception(message)

/** Finds the next episode for Kanbu's player without asking, the same way it was being watched (debrid or a streaming site). */
class NextEpisode(
    private val episodes: EpisodeSearch,
    private val debrid: DebridManager,
    private val catalog: Catalog,
    private val animePahe: AnimePahe,
    private val aniStream: AniStream,
    private val animeSuge: AnimeSuge,
    private val aniXo: AniXo,
) {
    /**
     * A playable link for [episode] through the debrid service in use: the batch that had the last episode first
     * (it usually has the next one), then the best cached source at the chosen quality and audio.
     * Throws [NextEpisodeException] when nothing plays straight away, so the caller can show the source list instead.
     */
    suspend fun debridUrl(malId: Int, episode: Int): String {
        val connected = debrid.connected.value
        val service = connected.firstOrNull { it.name == episodes.service } ?: connected.firstOrNull()
            ?: throw NextEpisodeException("Connect a debrid service to play the next episode")
        val client = debrid.client(service)

        episodes.lastPick(malId)?.takeIf { it.isPack }?.let { pack ->
            runCatching {
                val ready = client.prepare(pack.magnet, pack.infoHash) as? Prepared.Ready
                ready?.let { episodes.pickFile(it.files, episode) }?.let { client.streamUrl(it) }
            }.getOrNull()?.let { return it }
        }

        val sources = episodes.search(malId, episode, episodes.audio, service).sources
        val res = episodes.quality.resolution
        val atQuality = sources.filter { res == null || it.resolution == res }.ifEmpty { sources }
        // Known-cached first; a service that can't say gets a couple of tries. Never start an uncached download unasked.
        val tries = atQuality.filter { it.cached == true }.take(3) + atQuality.filter { it.cached == null }.take(2)
        for (source in tries) {
            val ready = runCatching { client.prepare(source.magnet, source.infoHash) }.getOrNull() as? Prepared.Ready ?: continue
            val file = episodes.pickFile(ready.files, episode) ?: continue
            episodes.rememberPick(malId, source)
            return client.streamUrl(file)
        }
        throw NextEpisodeException("Episode $episode isn't cached on ${service.label} yet")
    }

    /**
     * The page for [episode] on the streaming site [pageUrl] is from: AnimePahe, AniStream, AnimeSuge and AniXo are looked up properly;
     * elsewhere the episode number in the address goes up by one. Null when the page has no episode to change.
     */
    suspend fun sitePage(malId: Int, pageUrl: String, episode: Int): String? {
        val host = android.net.Uri.parse(pageUrl).host.orEmpty()
        if (malId > 0 && (host.contains("animepahe") || host.contains("anistream") || host.contains("animesuge") || host.contains("anixo"))) {
            runCatching {
                val anime = catalog.anime(malId)
                when {
                    host.contains("animepahe") -> animePahe.pageFor(anime, episode)
                    host.contains("animesuge") -> animeSuge.pageFor(anime, episode)
                    host.contains("anixo") -> aniXo.pageFor(anime, episode)
                    else -> aniStream.pageFor(anime, episode)
                }
            }.getOrNull()?.let { return it }
        }
        val match = EPISODE_IN_URL.findAll(pageUrl).lastOrNull() ?: return null
        val number = match.groups[2] ?: return null
        return pageUrl.replaceRange(number.range, episode.toString())
    }

    private companion object {
        /** "episode-12", "ep-12", "ep=12", "/episode/12" and the like. */
        val EPISODE_IN_URL = Regex("(?i)(episode|ep)[-_=/]?(\\d{1,4})(?!\\d)")
    }
}
