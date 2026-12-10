package com.ricky.kanbu.data.jikan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder

@Serializable
data class JikanList<T>(val data: List<T> = emptyList(), val pagination: Pagination? = null)

@Serializable
data class JikanSingle<T>(val data: T)

@Serializable
data class Pagination(@SerialName("has_next_page") val hasNextPage: Boolean = false)

@Serializable
data class Images(val jpg: ImageSet? = null)

@Serializable
data class ImageSet(
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("large_image_url") val largeImageUrl: String? = null,
)

@Serializable
data class Named(@SerialName("mal_id") val malId: Int = 0, val name: String = "")

@Serializable
data class Broadcast(
    val day: String? = null,
    val time: String? = null,
    val timezone: String? = null,
    val string: String? = null,
)

@Serializable
data class Anime(
    @SerialName("mal_id") val malId: Int,
    val title: String = "",
    @SerialName("title_english") val titleEnglish: String? = null,
    /** Jikan's title_japanese; AniList's "native". */
    @SerialName("title_japanese") val titleNative: String? = null,
    @SerialName("title_synonyms") val synonyms: List<String> = emptyList(),
    val images: Images? = null,
    val type: String? = null,
    val episodes: Int? = null,
    val status: String? = null,
    val airing: Boolean = false,
    val score: Double? = null,
    val rank: Int? = null,
    val members: Int? = null,
    val synopsis: String? = null,
    val season: String? = null,
    val year: Int? = null,
    val duration: String? = null,
    val rating: String? = null,
    val broadcast: Broadcast? = null,
    val genres: List<Named> = emptyList(),
    val studios: List<Named> = emptyList(),
    /** Jikan's /full returns these; AniList maps its streaming links here. */
    val streaming: List<StreamLink> = emptyList(),
    // AniList-only: Jikan and MAL never send these keys, so they stay empty there.
    @SerialName("kanbu_banner") val bannerUrl: String? = null,
    /** Next episode (in schedules, the listed one); time in epoch seconds. */
    @SerialName("kanbu_next_episode") val nextEpisode: Int? = null,
    @SerialName("kanbu_next_airing_at") val nextAiringAt: Long? = null,
    @SerialName("kanbu_related") val related: List<RelatedAnime> = emptyList(),
    /** AniList user counts per score 1..10; empty when unknown. */
    @SerialName("kanbu_score_distribution") val scoreDistribution: List<Int> = emptyList(),
) {
    val imageUrl: String? get() = images?.jpg?.largeImageUrl ?: images?.jpg?.imageUrl
}

@Serializable
data class RelatedAnime(val relation: String = "", val entry: AnimeRef)

@Serializable
data class StreamLink(
    val name: String = "",
    val url: String = "",
    // AniList-only (Jikan doesn't send these).
    @SerialName("kanbu_language") val language: String? = null,
    @SerialName("kanbu_notes") val notes: String? = null,
    @SerialName("kanbu_icon") val icon: String? = null,
    @SerialName("kanbu_color") val color: String? = null,
    /** What a site's streams offer ("Soft subs", "1080p", "Dub"); set by Kanbu for the Sites tab, never parsed. */
    @kotlinx.serialization.Transient val features: List<String> = emptyList(),
)

@Serializable
data class CharacterRole(
    val character: CharacterRef,
    val role: String = "",
    @SerialName("voice_actors") val voiceActors: List<VoiceActor> = emptyList(),
)

@Serializable
data class CharacterRef(
    @SerialName("mal_id") val malId: Int,
    val name: String = "",
    val images: Images? = null,
) {
    val imageUrl: String? get() = hiResImage(images?.jpg?.largeImageUrl ?: images?.jpg?.imageUrl)
}

/**
 * The full-size version of a character or staff picture: AniList's "large" in place of "medium",
 * and MAL's original in place of a resized "/r/WxH/" copy. Older saved URLs (favourites) get upgraded too.
 */
fun hiResImage(url: String?): String? = url
    ?.replace("/character/medium/", "/character/large/")
    ?.replace("/staff/medium/", "/staff/large/")
    ?.replace(Regex("""myanimelist\.net/r/\d+x\d+/"""), "myanimelist.net/")
    ?.replace(Regex("""\?s=[0-9a-f]+$"""), "")

@Serializable
data class VoiceActor(val person: Person, val language: String = "")

@Serializable
data class Person(val name: String = "")

@Serializable
data class Recommendation(val entry: AnimeRef)

@Serializable
data class AnimeRef(
    @SerialName("mal_id") val malId: Int,
    val title: String = "",
    val images: Images? = null,
    @SerialName("kanbu_title_english") val titleEnglish: String? = null,
    @SerialName("kanbu_title_native") val titleNative: String? = null,
    /** "TV", "Movie", "OVA"…; filled from AniList's format. */
    @SerialName("kanbu_type") val type: String? = null,
) {
    val imageUrl: String? get() = images?.jpg?.largeImageUrl ?: images?.jpg?.imageUrl
}

class JikanHttpException(val code: Int) : Exception("Jikan returned HTTP $code")

/** Throttled to stay under Jikan's 3 requests/second limit. */
@Serializable
data class JikanVideos(val promo: List<JikanPromo> = emptyList(), @SerialName("music_videos") val musicVideos: List<JikanMusicVideo> = emptyList())

@Serializable
data class JikanPromo(val title: String = "", val trailer: JikanTrailer? = null)

@Serializable
data class JikanMusicVideo(val title: String = "", val video: JikanTrailer? = null, val meta: JikanVideoMeta? = null)

@Serializable
data class JikanTrailer(
    @SerialName("youtube_id") val youtubeId: String? = null,
    val url: String? = null,
    @SerialName("embed_url") val embedUrl: String? = null,
    val images: JikanVideoImages? = null,
)

@Serializable
data class JikanVideoImages(
    @SerialName("maximum_image_url") val maximum: String? = null,
    @SerialName("large_image_url") val large: String? = null,
    @SerialName("image_url") val small: String? = null,
)

@Serializable
data class JikanVideoMeta(val title: String? = null, val author: String? = null)

@Serializable
data class JikanThemes(val openings: List<String> = emptyList(), val endings: List<String> = emptyList())

@Serializable
data class JikanNews(val title: String = "", val url: String = "", val date: String = "", val excerpt: String = "", val images: Images? = null)

@Serializable
data class JikanReview(
    val url: String = "",
    val date: String = "",
    val review: String = "",
    val score: Int = 0,
    val tags: List<String> = emptyList(),
    @SerialName("is_spoiler") val isSpoiler: Boolean = false,
    val reactions: JikanReactions? = null,
    val user: JikanReviewUser? = null,
)

@Serializable
data class JikanReactions(val overall: Int = 0)

@Serializable
data class JikanReviewUser(val username: String = "", val images: Images? = null)

class JikanApi(private val http: OkHttpClient, private val json: Json) {
    /** Jikan hides adult shows only when asked to, so ask unless 18+ is on. */
    private fun sfw() = if (com.ricky.kanbu.data.ContentFilter.showAdult) "" else "&sfw=true"

    private val base = "https://api.jikan.moe/v4"
    private val gate = Mutex()
    private var lastRequestAt = 0L

    suspend fun seasonNow(page: Int = 1): List<Anime> = list("/seasons/now?page=$page${sfw()}")
    suspend fun upcoming(page: Int = 1): List<Anime> = list("/seasons/upcoming?page=$page${sfw()}")
    suspend fun topAiring(page: Int = 1): List<Anime> = list("/top/anime?filter=airing&page=$page${sfw()}")
    suspend fun topAllTime(page: Int = 1): List<Anime> = list("/top/anime?page=$page${sfw()}")
    suspend fun popular(page: Int = 1): List<Anime> = list("/top/anime?filter=bypopularity&page=$page${sfw()}")

    /** Fallback for [com.ricky.kanbu.data.anilist.AniListApi.decade]: MAL's best-rated shows from the decade starting [startYear]. */
    suspend fun decade(startYear: Int, page: Int = 1): List<Anime> =
        list("/anime?start_date=$startYear-01-01&end_date=${startYear + 9}-12-31&order_by=score&sort=desc&page=$page${sfw()}")

    /** [day] is one of monday..sunday. */
    suspend fun schedule(day: String): List<Anime> = list("/schedules?filter=$day${sfw()}&limit=25")

    suspend fun search(query: String, page: Int = 1): List<Anime> {
        val q = URLEncoder.encode(query, "UTF-8")
        return list("/anime?q=$q&page=$page${sfw()}&order_by=members&sort=desc")
    }

    suspend fun anime(id: Int): Anime = single("/anime/$id/full")
    suspend fun characters(id: Int): List<CharacterRole> = list("/anime/$id/characters")
    suspend fun recommendations(id: Int): List<Recommendation> = list("/anime/$id/recommendations")
    suspend fun random(): Anime = single("/random/anime")
    suspend fun songs(id: Int): List<com.ricky.kanbu.data.Song> =
        single<JikanThemes>("/anime/$id/themes").let { t ->
            t.openings.map { com.ricky.kanbu.data.Song(true, it) } + t.endings.map { com.ricky.kanbu.data.Song(false, it) }
        }
    /** Promo videos (PVs, trailers) and opening/ending music videos MAL lists for the show, all on YouTube. */
    suspend fun youtubeVideos(id: Int): List<com.ricky.kanbu.data.VideoItem> {
        val all = single<JikanVideos>("/anime/$id/videos")
        fun item(title: String, v: JikanTrailer?, kind: String): com.ricky.kanbu.data.VideoItem? {
            v ?: return null
            // Jikan often gives only the embed link (and sometimes no picture), so both come from the video ID.
            val ytId = v.youtubeId ?: (v.url ?: v.embedUrl)?.let { com.ricky.kanbu.data.youtubeId(it) } ?: return null
            return com.ricky.kanbu.data.VideoItem(
                title = title.ifBlank { "Video" },
                thumbnail = com.ricky.kanbu.data.youtubeThumbnail(ytId),
                url = "https://www.youtube.com/watch?v=$ytId", site = "YouTube", kind = kind,
            )
        }
        val promos = all.promo.mapNotNull { item(it.title, it.trailer, com.ricky.kanbu.data.VideoItem.PROMO) }
        val music = all.musicVideos.mapNotNull { mv ->
            val song = listOfNotNull(mv.meta?.title, mv.meta?.author?.let { "by $it" }).joinToString(" ")
            item(listOf(mv.title, song).filter { it.isNotBlank() }.joinToString(" · "), mv.video, com.ricky.kanbu.data.VideoItem.MUSIC)
        }
        return promos + music
    }
    suspend fun news(id: Int): List<com.ricky.kanbu.data.NewsItem> =
        list<JikanNews>("/anime/$id/news").map {
            com.ricky.kanbu.data.NewsItem(it.title, it.url, it.images?.jpg?.imageUrl, it.excerpt, it.date.take(10))
        }

    /** Posters and key art MyAnimeList has for the show, largest size available. */
    suspend fun pictures(id: Int): List<String> =
        list<Images>("/anime/$id/pictures").mapNotNull { it.jpg?.largeImageUrl ?: it.jpg?.imageUrl }.distinct()

    /** MyAnimeList's reviews of the show (first page, about 20), preliminary and spoiler ones included. */
    suspend fun reviews(id: Int): List<com.ricky.kanbu.data.Review> =
        list<JikanReview>("/anime/$id/reviews?preliminary=true&spoilers=true").map {
            com.ricky.kanbu.data.Review(
                source = com.ricky.kanbu.data.Review.MAL,
                author = it.user?.username.orEmpty().ifBlank { "MAL user" },
                avatar = it.user?.images?.jpg?.imageUrl,
                score = it.score.takeIf { s -> s > 0 },
                summary = "",
                body = it.review.trim(),
                date = runCatching { java.time.OffsetDateTime.parse(it.date).toEpochSecond() }.getOrDefault(0L),
                url = it.url,
                helpful = it.reactions?.overall ?: 0,
                spoiler = it.isSpoiler,
                tags = it.tags,
            )
        }

    private suspend inline fun <reified T> list(path: String): List<T> =
        json.decodeFromString<JikanList<T>>(get(path)).data

    private suspend inline fun <reified T> single(path: String): T =
        json.decodeFromString<JikanSingle<T>>(get(path)).data

    private suspend fun throttle() = gate.withLock {
        val wait = lastRequestAt + 400 - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastRequestAt = System.currentTimeMillis()
    }

    /**
     * When Jikan can't be reached (its server is often down), every call fails at once for a few minutes instead of
     * each waiting out the connection timeout, so screens fall back to MAL or AniList straight away.
     */
    @Volatile private var unreachableUntil = 0L

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < unreachableUntil) throw IOException("Jikan is unreachable right now")
        var lastError: Exception? = null
        for (attempt in 0 until 3) {
            throttle()
            val request = Request.Builder()
                .url(base + path)
                .header("User-Agent", "Kanbu/0.1 (Android)")
                .build()
            // Network errors (server unreachable) are thrown straight away so the caller can fall back to MAL.
            val call = try {
                http.newCall(request).execute()
            } catch (e: IOException) {
                unreachableUntil = System.currentTimeMillis() + UNREACHABLE_PAUSE_MS
                throw e
            }
            call.use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) return@withContext body
                // 429 (rate limited) and 5xx are worth retrying; anything else is final.
                if (response.code != 429 && response.code < 500) throw JikanHttpException(response.code)
                lastError = JikanHttpException(response.code)
            }
            delay(1000L * (attempt + 1))
        }
        throw lastError ?: IOException("Couldn't reach Jikan")
    }

    private companion object {
        const val UNREACHABLE_PAUSE_MS = 5 * 60_000L
    }
}
