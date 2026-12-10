package com.ricky.kanbu.data.mal

import com.ricky.kanbu.data.NewsItem
import com.ricky.kanbu.data.Song
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.AnimeRef
import com.ricky.kanbu.data.jikan.Broadcast
import com.ricky.kanbu.data.jikan.ImageSet
import com.ricky.kanbu.data.jikan.Images
import com.ricky.kanbu.data.jikan.Named
import com.ricky.kanbu.data.jikan.Recommendation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.time.LocalDate

@Serializable
data class MalTheme(val text: String = "")

@Serializable
data class MalThemes(
    @SerialName("opening_themes") val openings: List<MalTheme> = emptyList(),
    @SerialName("ending_themes") val endings: List<MalTheme> = emptyList(),
)

private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

/** Stops runaway paging; real shows have far fewer. */
private const val MAX_NEWS_PAGES = 30

/** Scrapes a MAL "/anime/{id}/_/news" page. */
internal fun parseNews(html: String): List<NewsItem> {
    fun clean(s: String) = s.replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()
    return html.split("<div class=\"clearfix\"><div class=\"picSurround").drop(1).mapNotNull { block ->
        val link = Regex("<a href=\"(/news/\\d+)\"><strong>(.*?)</strong>", RegexOption.DOT_MATCHES_ALL).find(block) ?: return@mapNotNull null
        val image = Regex("data-src=\"([^\"]+)\"").find(block)?.groupValues?.get(1)?.replace("/r/50x78/", "/r/200x312/")
        val excerpt = Regex("<p>(.*?)<a href=\"/news/\\d+\">read more", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)
        val date = Regex("<p class=\"lightLink spaceit\">(.*?) by ", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)
        NewsItem(
            title = clean(link.groupValues[2]),
            url = "https://myanimelist.net" + link.groupValues[1],
            image = image,
            excerpt = clean(excerpt.orEmpty()).removeSuffix("...").trim() + "…",
            date = clean(date.orEmpty()),
        )
    }
}

/**
 * Scrapes MAL's reviews page ("/anime/{id}/_/reviews"): its first 20 reviews, the way Jikan's /reviews gives them.
 * Each review sits in a "review-element" block with the author, date, tags, full text, score and reactions.
 */
internal fun parseReviews(html: String): List<com.ricky.kanbu.data.Review> {
    fun decode(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<")
        .replace("&gt;", ">").replace("&nbsp;", " ")
        .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value }
    val dateFormat = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.US)
    return html.split("<div class=\"review-element js-review-element\"").drop(1).mapNotNull { block ->
        val author = Regex("<div class=\"username\">\\s*<a[^>]*>([^<]+)</a>").find(block)?.groupValues?.get(1)?.trim()
            ?: return@mapNotNull null
        val textHtml = Regex("<div class=\"text\">(.*?)<div class=\"rating", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)
            ?: return@mapNotNull null
        // The "..." shown before "read more" goes; the hidden rest of the text stays.
        val body = decode(
            textHtml.replace(Regex("<span class=\"js-visible\"[^>]*>.*?</span>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("(?i)<br\\s*/?>"), "\n").replace(Regex("<[^>]+>"), ""),
        ).lines().joinToString("\n") { it.trim() }.replace(Regex("\n{3,}"), "\n\n").trim()
        val tagMatches = Regex("<div class=\"tag ([^\"]*)\"[^>]*>(?:<i[^>]*></i>)?([^<]*)<").findAll(block).toList()
        val reviewId = Regex("data-id=\"(\\d+)\" data-val=").find(block)?.groupValues?.get(1)
        com.ricky.kanbu.data.Review(
            source = com.ricky.kanbu.data.Review.MAL,
            author = decode(author),
            avatar = Regex("<div class=\"thumb\">.*?<img[^>]*?data-src=\"([^\"]+)\"", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1),
            score = Regex("Rating:\\s*<span class=\"num\">(\\d+)</span>").find(block)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 },
            summary = "",
            body = body,
            date = Regex("class=\"update_at\">([^<]+)<").find(block)?.groupValues?.get(1)?.trim()?.let {
                runCatching { java.time.LocalDate.parse(it, dateFormat).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond() }.getOrNull()
            } ?: 0L,
            url = reviewId?.let { "https://myanimelist.net/reviews.php?id=$it" }.orEmpty(),
            helpful = Regex("\"num\":(\\d+)").find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 0,
            spoiler = tagMatches.any { it.groupValues[1].split(' ').contains("spoiler") },
            tags = tagMatches.map { decode(it.groupValues[2]).trim() }.filter { it.isNotBlank() },
        )
    }
}

@Serializable
data class MalPictures(val pictures: List<MalPicture> = emptyList())

@Serializable
data class MalCatalogPage(val data: List<MalCatalogItem> = emptyList())

@Serializable
data class MalCatalogItem(val node: MalAnime)

@Serializable
data class MalAnime(
    val id: Int,
    val title: String = "",
    @SerialName("main_picture") val mainPicture: MalPicture? = null,
    @SerialName("alternative_titles") val alternativeTitles: MalAltTitles? = null,
    val synopsis: String? = null,
    val mean: Double? = null,
    val rank: Int? = null,
    @SerialName("num_list_users") val members: Int? = null,
    @SerialName("media_type") val mediaType: String? = null,
    val status: String? = null,
    @SerialName("num_episodes") val numEpisodes: Int = 0,
    @SerialName("start_season") val startSeason: MalSeason? = null,
    val broadcast: MalBroadcast? = null,
    val genres: List<MalNamed> = emptyList(),
    val studios: List<MalNamed> = emptyList(),
    val rating: String? = null,
    val recommendations: List<MalCatalogItem> = emptyList(),
)

@Serializable
data class MalAltTitles(val en: String? = null, val ja: String? = null, val synonyms: List<String> = emptyList())

@Serializable
data class MalSeason(val year: Int? = null, val season: String? = null)

@Serializable
data class MalBroadcast(
    @SerialName("day_of_the_week") val day: String? = null,
    @SerialName("start_time") val startTime: String? = null,
)

@Serializable
data class MalNamed(val id: Int = 0, val name: String = "")

/** Fallback when Jikan is unreachable; needs only the Client ID and has no character lists. */
class MalCatalog(private val http: OkHttpClient, private val json: Json, private val clientId: String) {

    val isAvailable: Boolean get() = clientId.isNotBlank()

    private val base = "https://api.myanimelist.net/v2"
    private val listFields = "id,title,main_picture,alternative_titles,mean,media_type,num_episodes,status,start_season,broadcast"
    private val detailFields = "$listFields,synopsis,rank,num_list_users,genres,studios,rating,recommendations"

    suspend fun search(query: String): List<Anime> =
        page("/anime?q=${URLEncoder.encode(query.take(64), "UTF-8")}&limit=50&fields=$listFields")

    suspend fun ranking(type: String): List<Anime> = page("/anime/ranking?ranking_type=$type&limit=50&fields=$listFields")

    suspend fun seasonNow(): List<Anime> {
        val (year, season) = currentSeason()
        return page("/anime/season/$year/$season?sort=anime_num_list_users&limit=100&fields=$listFields")
    }

    /** MAL has no schedule endpoint, so this filters this season's shows by broadcast day. */
    suspend fun schedule(day: String): List<Anime> {
        val (year, season) = currentSeason()
        return fetch<MalCatalogPage>("/anime/season/$year/$season?sort=anime_num_list_users&limit=300&fields=$listFields")
            .data.map { it.node }
            .filter { it.broadcast?.day == day && it.status == "currently_airing" }
            .map { it.toAnime() }
    }

    suspend fun anime(id: Int): Anime = fetch<MalAnime>("/anime/$id?fields=$detailFields").toAnime()

    suspend fun songs(id: Int): List<Song> {
        val a = fetch<MalThemes>("/anime/$id?fields=opening_themes,ending_themes")
        return a.openings.map { Song(true, it.text) } + a.endings.map { Song(false, it.text) }
    }

    /**
     * Every article on the show's MAL news list. MAL has no news API, so this reads the news pages
     * ("/anime/{id}/_/news", then "?p=2", "?p=3"…) until there's no next page.
     */
    suspend fun news(id: Int): List<NewsItem> = withContext(Dispatchers.IO) {
        val all = mutableListOf<NewsItem>()
        var page = 1
        while (page <= MAX_NEWS_PAGES) {
            val url = "https://myanimelist.net/anime/$id/_/news" + if (page > 1) "?p=$page" else ""
            val html = try {
                // A desktop browser's signature: with an Android one MAL sends its mobile layout, which parseNews can't read.
                http.newCall(Request.Builder().url(url).header("User-Agent", DESKTOP_UA).build()).execute().use { r ->
                    if (!r.isSuccessful) {
                        // A later page failing still leaves the earlier ones worth showing.
                        if (page > 1) return@withContext all
                        throw MalException("MyAnimeList returned HTTP ${r.code}")
                    }
                    r.body?.string().orEmpty()
                }
            } catch (e: IOException) {
                if (page > 1) return@withContext all
                throw MalException("Couldn't reach MyAnimeList")
            }
            val parsed = parseNews(html)
            // Page 1 with no articles but a news list on it means MAL changed its layout: fail, so Jikan gets a go.
            if (page == 1 && parsed.isEmpty() && html.contains("/news/")) throw MalException("Couldn't read MyAnimeList's news page")
            val items = parsed.filter { item -> all.none { it.url == item.url } }
            all += items
            if (items.isEmpty() || !html.contains("?p=${page + 1}")) break
            page++
        }
        all
    }

    /** Posters and key art MAL has for the show (the API's pictures field), largest size first. */
    suspend fun pictures(id: Int): List<String> =
        fetch<MalPictures>("/anime/$id?fields=pictures").pictures.mapNotNull { it.large ?: it.medium }.distinct()

    /** MAL's first page of reviews (about 20), read from the website: MAL's API has no reviews. */
    suspend fun reviews(id: Int): List<com.ricky.kanbu.data.Review> = withContext(Dispatchers.IO) {
        val html = try {
            http.newCall(Request.Builder().url("https://myanimelist.net/anime/$id/_/reviews").header("User-Agent", DESKTOP_UA).build()).execute().use { r ->
                if (!r.isSuccessful) throw MalException("MyAnimeList returned HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw MalException("Couldn't reach MyAnimeList")
        }
        val reviews = parseReviews(html)
        // Review blocks on the page but none read means MAL changed its layout.
        if (reviews.isEmpty() && html.contains("review-element")) throw MalException("Couldn't read MyAnimeList's reviews page")
        reviews
    }

    suspend fun recommendations(id: Int): List<Recommendation> =
        fetch<MalAnime>("/anime/$id?fields=recommendations").recommendations.map { rec ->
            Recommendation(
                AnimeRef(rec.node.id, rec.node.title, Images(ImageSet(rec.node.mainPicture?.medium, rec.node.mainPicture?.large)))
            )
        }

    private suspend fun page(path: String): List<Anime> = fetch<MalCatalogPage>(path).data.map { it.node.toAnime() }

    private suspend inline fun <reified T> fetch(path: String): T = json.decodeFromString(get(path))

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        if (!isAvailable) throw MalException("No MyAnimeList Client ID in this build")
        // MAL leaves adult shows out unless nsfw=true is sent.
        val full = if (com.ricky.kanbu.data.ContentFilter.showAdult) path + (if ('?' in path) "&" else "?") + "nsfw=true" else path
        val request = Request.Builder().url(base + full).header("X-MAL-CLIENT-ID", clientId).build()
        try {
            http.newCall(request).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw MalException("MyAnimeList returned HTTP ${r.code}")
                body
            }
        } catch (e: IOException) {
            throw MalException("Couldn't reach MyAnimeList")
        }
    }

    private fun currentSeason(): Pair<Int, String> {
        val now = LocalDate.now()
        val season = when (now.monthValue) {
            in 1..3 -> "winter"
            in 4..6 -> "spring"
            in 7..9 -> "summer"
            else -> "fall"
        }
        return now.year to season
    }
}

internal fun MalAnime.toAnime(): Anime {
    val type = when (mediaType) {
        null -> null
        "tv", "ova", "ona" -> mediaType.uppercase()
        "movie" -> "Movie"
        "special" -> "Special"
        "music" -> "Music"
        else -> mediaType.replaceFirstChar { it.uppercase() }
    }
    val statusText = when (status) {
        "currently_airing" -> "Currently Airing"
        "finished_airing" -> "Finished Airing"
        "not_yet_aired" -> "Not yet aired"
        else -> status
    }
    val broadcastText = broadcast?.day?.let { d ->
        "${d.replaceFirstChar { it.uppercase() }}s" + (broadcast.startTime?.let { " at $it (JST)" } ?: "")
    }
    return Anime(
        malId = id,
        title = title,
        titleEnglish = alternativeTitles?.en?.takeIf { it.isNotBlank() },
        titleNative = alternativeTitles?.ja?.takeIf { it.isNotBlank() },
        synonyms = alternativeTitles?.synonyms.orEmpty().filter { it.isNotBlank() },
        images = Images(ImageSet(mainPicture?.medium, mainPicture?.large)),
        type = type,
        episodes = numEpisodes.takeIf { it > 0 },
        status = statusText,
        airing = status == "currently_airing",
        score = mean,
        rank = rank,
        members = members,
        synopsis = synopsis,
        season = startSeason?.season,
        year = startSeason?.year,
        rating = rating,
        broadcast = Broadcast(day = broadcast?.day, time = broadcast?.startTime, string = broadcastText),
        genres = genres.map { Named(it.id, it.name) },
        studios = studios.map { Named(it.id, it.name) },
    )
}
