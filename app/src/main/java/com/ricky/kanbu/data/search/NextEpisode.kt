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
    private val justAnime: JustAnime,
    private val kuroko: Kuroko,
    private val animeX: AnimeX,
    private val aniPm: AniPm,
    private val yomi: Yomi,
) {
    /**
     * A playable link for [episode] through the debrid service in use: the batch that had the last episode first
     * (it usually has the next one), then the best cached source at the chosen quality and audio.
     * Throws [NextEpisodeException] when nothing plays straight away, so the caller can show the source list instead.
     * [onlyCached]: getting it ready before anyone asked for it, so only sources known to be cached are tried (asking
     * some services about an uncached one starts downloading it). [confirmPick] when it does get played.
     */
    suspend fun debridUrl(malId: Int, episode: Int, onlyCached: Boolean = false): String {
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

        val sources = recentSearch?.takeIf { it.matches(malId, episode, episodes.audio, service.name) }?.sources
            ?: episodes.search(malId, episode, episodes.audio, service).sources.also {
                recentSearch = Search(malId, episode, episodes.audio, service.name, it)
            }
        val res = episodes.quality.resolution
        val atQuality = sources.filter { res == null || it.resolution == res }.ifEmpty { sources }
        // Known-cached first; a service that can't say gets a couple of tries. Never start an uncached download unasked.
        val tries = atQuality.filter { it.cached == true }.take(3) +
            if (onlyCached) emptyList() else atQuality.filter { it.cached == null }.take(2)
        for (source in tries) {
            val ready = runCatching { client.prepare(source.magnet, source.infoHash) }.getOrNull() as? Prepared.Ready ?: continue
            val file = episodes.pickFile(ready.files, episode) ?: continue
            val link = client.streamUrl(file)
            if (onlyCached) unconfirmed = Pick(malId, episode, source) else episodes.rememberPick(malId, source)
            return link
        }
        throw NextEpisodeException("Episode $episode isn't cached on ${service.label} yet")
    }

    /**
     * The page for [episode] on the streaming site [pageUrl] is from: AnimePahe, AniStream, AnimeSuge, AniXo, JustAnime, Kuroko, AnimeX, AniPM and Yomi are looked up properly;
     * elsewhere the episode number in the address goes up by one. Null when the page has no episode to change.
     */
    suspend fun sitePage(malId: Int, pageUrl: String, episode: Int): String? {
        val host = android.net.Uri.parse(pageUrl).host.orEmpty()
        if (malId > 0 && (host.contains("animepahe") || host.contains("anistream") || host.contains("animesuge") || host.contains("anixo") || host.contains("justanime") || host.contains("kuroko") || host.contains("animex") || host.contains("anipm") || host.contains("yomi.to"))) {
            runCatching {
                val anime = catalog.anime(malId)
                when {
                    host.contains("animepahe") -> animePahe.pageFor(anime, episode)
                    host.contains("animesuge") -> animeSuge.pageFor(anime, episode)
                    host.contains("anixo") -> aniXo.pageFor(anime, episode)
                    host.contains("justanime") -> justAnime.pageFor(anime, episode)
                    host.contains("kuroko") -> kuroko.pageFor(anime, episode)
                    host.contains("animex") -> animeX.pageFor(anime, episode)
                    host.contains("anipm") -> aniPm.pageFor(anime, episode)
                    host.contains("yomi.to") -> yomi.pageFor(anime, episode)
                    else -> aniStream.pageFor(anime, episode)
                }
            }.getOrNull()?.let { return it }
        }
        val match = EPISODE_IN_URL.findAll(pageUrl).lastOrNull() ?: return null
        val number = match.groups[2] ?: return null
        return pageUrl.replaceRange(number.range, episode.toString())
    }

    /** The episode [debridUrl] got ready early is playing now: remember its source for the show, like any other. */
    fun confirmPick(malId: Int, episode: Int) {
        unconfirmed?.takeIf { it.malId == malId && it.episode == episode }?.let { episodes.rememberPick(malId, it.source) }
        unconfirmed = null
    }

    private class Pick(val malId: Int, val episode: Int, val source: EpisodeSource)
    @Volatile private var unconfirmed: Pick? = null

    /** The last search, so one made ahead of time isn't repeated when Next Episode is tapped a few minutes later. */
    private class Search(val malId: Int, val episode: Int, val audio: AudioChoice, val service: String, val sources: List<EpisodeSource>) {
        private val at = android.os.SystemClock.elapsedRealtime()
        fun matches(malId: Int, episode: Int, audio: AudioChoice, service: String) =
            this.malId == malId && this.episode == episode && this.audio == audio && this.service == service &&
                android.os.SystemClock.elapsedRealtime() - at < 15 * 60_000L
    }
    @Volatile private var recentSearch: Search? = null

    private companion object {
        /** "episode-12", "ep-12", "ep=12", "/episode/12" and the like. */
        val EPISODE_IN_URL = Regex("(?i)(episode|ep)[-_=/]?(\\d{1,4})(?!\\d)")
    }
}
