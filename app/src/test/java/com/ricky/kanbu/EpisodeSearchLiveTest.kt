package com.ricky.kanbu

import com.ricky.kanbu.data.debrid.DebridFile
import com.ricky.kanbu.data.search.AudioChoice
import com.ricky.kanbu.data.search.EpisodeSearchClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs episode search against the real anime-search Worker and Nyaa, as the app does
 * (feeds downloaded from this machine, ranked by the Worker).
 * Skipped unless run with -Pkanbu.liveTests=true and search.token set in local.properties.
 */
class EpisodeSearchLiveTest {
    private val client = EpisodeSearchClient(
        OkHttpClient(),
        Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; isLenient = true },
        { BuildConfig.SEARCH_BASE_URL.trimEnd('/') },
        { BuildConfig.SEARCH_TOKEN },
    )

    private fun live() = assumeTrue(System.getProperty("kanbu.liveTests") == "true" && BuildConfig.SEARCH_TOKEN.isNotBlank())

    @Test
    fun findsFrierenEpisodeFiveSubbed() = runBlocking {
        live()
        val r = client.search(malId = 52991, episode = 5, audio = AudioChoice.SUB)
        println("searched \"${r.searchedTitle}\", season ${r.season}, ${r.sources.size} sources, ${r.skippedFeeds} feeds skipped")
        r.sources.take(3).forEach { println("  ${it.resolution}p ${it.audio} ${it.seeders} seeds  ${it.title}") }
        assertTrue("expected results", r.sources.isNotEmpty())
        assertEquals(1, r.season)
        assertTrue("subs only", r.sources.none { it.audio == "dub" || it.audio == "raw" })
        assertTrue("magnets present", r.sources.all { it.magnet.startsWith("magnet:?xt=urn:btih:") && it.infoHash.length == 40 })
        assertEquals(1080, r.sources.first().resolution)
        assertTrue("the single-episode release is found", r.sources.any { it.match == "exact" })
    }

    @Test
    fun dubSearchOnlyReturnsDubOrDualAudio() = runBlocking {
        live()
        val r = client.search(malId = 52991, episode = 5, audio = AudioChoice.DUB)
        println("dub: ${r.sources.size} sources")
        assertTrue(r.sources.all { it.audio == "dub" || it.audio == "dual" })
    }

    @Test
    fun picksTheEpisodeInsideABatch() = runBlocking {
        live()
        val files = listOf(
            DebridFile("[SubsPlease] Sousou no Frieren - 04 (1080p).mkv", 1_400_000_000, "a"),
            DebridFile("[SubsPlease] Sousou no Frieren - 05 (1080p).mkv", 1_400_000_000, "b"),
            DebridFile("[SubsPlease] Sousou no Frieren - 05 (1080p).ass", 50_000, "c"),
            DebridFile("NCOP1.mkv", 90_000_000, "d"),
        )
        assertEquals("b", client.pickFile(files, 5)?.ref)
        assertNull(client.pickFile(files, 9))
    }
}
