package com.ricky.kanbu.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** One episode for the Episodes tab; everything but the number may be unknown. [airDate] is yyyy-MM-dd, [minutes] its length. */
@Serializable
data class EpisodeInfo(
    val number: Int,
    val title: String? = null,
    val description: String? = null,
    val image: String? = null,
    val airDate: String? = null,
    val minutes: Int? = null,
)

/** Episode names, descriptions and thumbnails (TheTVDB and AniDB data) by MAL ID, from ani.zip. No key needed. */
class AniZip(private val http: OkHttpClient, private val json: Json) {
    /** Empty when ani.zip doesn't know the show; throws when it can't be reached. */
    suspend fun episodes(malId: Int): List<EpisodeInfo> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.ani.zip/mappings?mal_id=$malId").build()
        http.newCall(request).execute().use { res ->
            if (res.code == 404) return@withContext emptyList()
            if (!res.isSuccessful) throw IOException("Couldn't load episodes (HTTP ${res.code}).")
            parseAniZip(json, res.body?.string().orEmpty())
        }
    }
}

/** Regular episodes only: specials have keys like "S1". */
fun parseAniZip(json: Json, body: String): List<EpisodeInfo> {
    val episodes = json.parseToJsonElement(body).jsonObject["episodes"] as? JsonObject ?: return emptyList()
    return episodes.mapNotNull { (key, value) ->
        val number = key.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
        val e = value as? JsonObject ?: return@mapNotNull null
        val titles = e["title"] as? JsonObject
        EpisodeInfo(
            number = number,
            title = listOf("en", "x-jat", "ja").firstNotNullOfOrNull { episodeName(titles?.text(it)) },
            description = cleanEpisodeText(e.text("overview")) ?: cleanEpisodeText(e.text("summary")),
            image = e.text("image")?.replaceFirst("http://", "https://"),
            airDate = (e.text("airDateUtc") ?: e.text("airdate"))?.take(10),
            minutes = listOf("runtime", "length").firstNotNullOfOrNull { k -> e.text(k)?.toDoubleOrNull()?.toInt()?.takeIf { it > 0 } },
        )
    }.sortedBy { it.number }
}

/**
 * True for an episode that isn't out yet. The show's next airing episode ([next], at [nextAt] epoch seconds) decides
 * when known, since it's to the minute; otherwise the episode's own air date.
 */
fun EpisodeInfo.isUpcoming(next: Int?, nextAt: Long?, nowSeconds: Long, today: java.time.LocalDate): Boolean {
    if (next != null && nextAt != null) return number > next || (number == next && nowSeconds < nextAt)
    return airDate?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }?.isAfter(today) == true
}

/** How much of an episode has been played, 0..1; null when there's nothing to show. A watched one not being replayed is full. */
fun episodeProgress(positionMs: Long, lengthMs: Long, watched: Boolean): Float? = when {
    positionMs > 0 && lengthMs > 0 -> (positionMs.toFloat() / lengthMs).coerceIn(0f, 1f)
    watched -> 1f
    else -> null
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

private val PLACEHOLDER_NAME = Regex("""(episode\s*#?\d+|tba|tbd)""", RegexOption.IGNORE_CASE)

/** Null for placeholders like "Episode 5" or "TBA". AniDB writes apostrophes as backticks. */
private fun episodeName(name: String?): String? = name?.replace('`', '\'')?.trim()?.takeIf { it.isNotEmpty() && !PLACEHOLDER_NAME.matches(it) }

/** Drops AniDB's "Source: crunchyroll" line and turns its "http://anidb.net/ch123 [Name]" links into names. */
private fun cleanEpisodeText(text: String?): String? = text
    ?.replace(Regex("""https?://anidb\.net/\S+\s*\[([^\]]*)]"""), "$1")
    ?.replace('`', '\'')
    ?.replace(Regex("""(?im)^\s*source:.*$"""), "")
    ?.trim()?.takeIf { it.isNotEmpty() }

private val STILL_TITLE = Regex("""Episode (\d+)(?:\s*[-:]\s*(.*))?""", RegexOption.IGNORE_CASE)

/**
 * Every episode from 1 on, known or not: [total] of them if the show's length is known, otherwise up to the
 * latest one [infos] or [aired] mentions. AniList's [stills] ("Episode 3 - Name") fill in missing names and pictures.
 */
fun buildEpisodeList(infos: List<EpisodeInfo>, stills: List<Still>, total: Int?, aired: Int): List<EpisodeInfo> {
    val byNumber = infos.associateBy { it.number }
    val stillByNumber = stills.mapNotNull { s ->
        val m = STILL_TITLE.matchEntire(s.title.trim()) ?: return@mapNotNull null
        val number = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
        number to EpisodeInfo(number, episodeName(m.groupValues[2]), image = s.url)
    }.toMap()
    val count = total?.takeIf { it > 0 } ?: maxOf(infos.maxOfOrNull { it.number } ?: 0, stillByNumber.keys.maxOrNull() ?: 0, aired)
    return (1..count).map { n ->
        val info = byNumber[n] ?: EpisodeInfo(n)
        val still = stillByNumber[n]
        info.copy(title = info.title ?: still?.title, image = info.image ?: still?.image)
    }
}
