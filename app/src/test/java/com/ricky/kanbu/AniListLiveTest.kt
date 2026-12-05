package com.ricky.kanbu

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
    fun descriptionCleanup() {
        assertEquals("Line one\nLine two italic & more", cleanDescription("Line one<br>Line two <i>italic</i> &amp; more"))
    }
}
