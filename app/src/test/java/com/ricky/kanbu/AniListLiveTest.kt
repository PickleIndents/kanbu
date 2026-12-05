package com.ricky.kanbu

import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import com.ricky.kanbu.data.anilist.AniListApi
import com.ricky.kanbu.data.anilist.cleanDescription
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Calls the real AniList API. Skipped unless run with -Dkanbu.liveTests=true
 * (set in app/build.gradle.kts when the Gradle property kanbu.liveTests is passed).
 */
class AniListLiveTest {

    private val api = AniListApi(
        OkHttpClient(),
        Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; isLenient = true },
    )

    private fun live() = assumeTrue(System.getProperty("kanbu.liveTests") == "true")

    @Test
    fun listsHaveMalIds() = runBlocking {
        live()
        for ((name, list) in listOf(
            "season" to api.seasonNow(),
            "airing" to api.topAiring(),
            "popular" to api.popular(),
            "top" to api.topAllTime(),
            "upcoming" to api.upcoming(),
        )) {
            println("$name: ${list.size} shows, first = ${list.firstOrNull()?.title}")
            assertTrue("$name is empty", list.isNotEmpty())
            assertTrue("$name has a show without a MAL id", list.all { it.malId > 0 })
            assertTrue("$name has a show without a cover", list.all { !it.imageUrl.isNullOrBlank() })
        }
    }

    @Test
    fun searchFindsFrieren() = runBlocking {
        live()
        val results = api.search("frieren")
        println("search: ${results.take(3).map { it.title }}")
        assertTrue(results.any { it.malId == 52991 })
    }

    @Test
    fun scheduleForEachDay() = runBlocking {
        live()
        val days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
        val counts = days.associateWith { api.schedule(it).size }
        println("schedule: $counts")
        assertTrue("whole week is empty", counts.values.sum() > 0)
    }

    @Test
    fun detailCharactersRecommendations() = runBlocking {
        live()
        val anime = api.anime(52991)
        println("detail: ${anime.title} / ${anime.titleEnglish} / ${anime.episodes} eps / ${anime.score} / ${anime.genres.map { it.name }} / ${anime.studios.map { it.name }}")
        assertEquals(52991, anime.malId)
        assertEquals(28, anime.episodes)
        println("score distribution: ${anime.scoreDistribution}")
        assertEquals(10, anime.scoreDistribution.size)
        assertTrue(anime.scoreDistribution[9] > anime.scoreDistribution[0])
        assertEquals("葬送のフリーレン", anime.titleNative)
        assertEquals("Frieren: Beyond Journey’s End", anime.titleEnglish)
        assertTrue(!anime.synopsis.isNullOrBlank() && !anime.synopsis!!.contains("<br"))

        val chars = api.characters(52991)
        println("characters: ${chars.take(3).map { "${it.character.name} (${it.role}) VA ${it.voiceActors.firstOrNull()?.person?.name}" }}")
        assertTrue(chars.isNotEmpty())
        assertTrue(chars.all { it.character.malId > 1_000_000_000 })
        assertEquals("Main", chars.first().role)

        val recs = api.recommendations(52991)
        println("recommendations: ${recs.take(3).map { it.entry.title }}")
        assertTrue(recs.isNotEmpty() && recs.all { it.entry.malId > 0 })

        val random = api.random()
        println("random: ${random.title} (${random.malId})")
        assertTrue(random.malId > 0)
    }

    @Test
    fun searchModes() = runBlocking {
        live()
        val filter = com.ricky.kanbu.data.anilist.SearchFilter(
            formats = setOf("TV"), minScore = 8, genres = setOf("Action", "Fantasy"), fromYear = 2015, minEpisodes = 12,
        )
        val filtered = api.advancedSearch(filter)
        println("advanced: ${filtered.size} shows, e.g. ${filtered.take(3).map { "${it.title} ${it.type} ${it.score} ${it.year} ${it.episodes}eps ${it.genres.map { g -> g.name }}" }}")
        assertTrue(filtered.isNotEmpty())
        assertTrue(filtered.all { it.type == "TV" && (it.score ?: 0.0) >= 8.0 })

        val season = api.seasonal("FALL", 2024, setOf("Comedy"))
        println("fall 2024 comedy: ${season.size}, first = ${season.firstOrNull()?.title}")
        assertTrue(season.isNotEmpty() && season.all { it.year == 2024 })

        val search = api.search("frieren")
        assertTrue("search results should carry a synopsis", search.first().synopsis?.isNotBlank() == true)

        val isekai = api.byTag("Isekai")
        println("isekai: ${isekai.size}, first = ${isekai.take(3).map { it.title }}")
        assertTrue(isekai.size >= 20)
        val shounenSports = api.advancedSearch(com.ricky.kanbu.data.anilist.SearchFilter(tags = setOf("Shounen", "Volleyball")))
        println("shounen+volleyball: ${shounenSports.take(3).map { it.title }}")
        assertTrue(shounenSports.any { it.title.contains("Haikyuu", ignoreCase = true) })
        // Every tag offered in the app must exist on AniList (a typo would silently return nothing). One request.
        val request = okhttp3.Request.Builder().url("https://graphql.anilist.co")
            .post("""{"query":"{ MediaTagCollection { name } }"}""".toRequestBody("application/json".toMediaType()))
            .build()
        val body = OkHttpClient().newCall(request).execute().use { it.body!!.string() }
        val known = Json.parseToJsonElement(body).jsonObject["data"]!!.jsonObject["MediaTagCollection"]!!.jsonArray
            .map { it.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
        val missing = (com.ricky.kanbu.ui.screens.DEMOGRAPHICS + com.ricky.kanbu.ui.screens.THEMES + com.ricky.kanbu.ui.screens.SPORTS) - known
        assertTrue("unknown tags: $missing", missing.isEmpty())

        val genres = api.genresFor(listOf(52991, 5114))
        println("genres: $genres")
        assertTrue(genres[52991]?.contains("Fantasy") == true)
    }

    @Test
    fun descriptionCleanup() {
        assertEquals("Line one\nLine two italic & more", cleanDescription("Line one<br>Line two <i>italic</i> &amp; more"))
    }
}
