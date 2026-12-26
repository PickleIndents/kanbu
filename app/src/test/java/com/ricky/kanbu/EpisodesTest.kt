package com.ricky.kanbu

import com.ricky.kanbu.data.EpisodeInfo
import com.ricky.kanbu.data.Still
import com.ricky.kanbu.data.buildEpisodeList
import com.ricky.kanbu.data.episodeProgress
import com.ricky.kanbu.data.isUpcoming
import com.ricky.kanbu.data.parseAniZip
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesRegularEpisodesInOrder() {
        val eps = parseAniZip(json, """{"episodes":{
            "10":{"title":{"en":"Episode 10","x-jat":null},"airdate":"2026-03-27","length":25},
            "2":{"title":{"en":null,"x-jat":"I`m Luffy"},"summary":"Meet http://anidb.net/ch1 [Spike].\nSource: crunchyroll"},
            "1":{"title":{"en":"Asteroid Blues"},"overview":"A bounty.","image":"http://x/1.jpg","airDateUtc":"1998-04-03T08:00:00Z","runtime":24,"length":25},
            "S1":{"title":{"en":"Special"}}}}""")
        assertEquals(listOf(1, 2, 10), eps.map { it.number })
        assertEquals(EpisodeInfo(1, "Asteroid Blues", "A bounty.", "https://x/1.jpg", "1998-04-03", 24), eps[0])
        assertEquals("I'm Luffy", eps[1].title)
        assertEquals("Meet Spike.", eps[1].description)
        assertNull(eps[2].title)
        assertNull(eps[1].minutes)
        assertEquals(25, eps[2].minutes)
    }

    @Test
    fun knowsWhichEpisodesAreOut() {
        val today = java.time.LocalDate.of(2026, 12, 26)
        fun upcoming(n: Int, next: Int? = null, at: Long? = null, date: String? = null) = EpisodeInfo(n, airDate = date).isUpcoming(next, at, 1000, today)
        assertEquals(listOf(false, true, true), listOf(4, 5, 6).map { upcoming(it, next = 5, at = 2000) })
        // Saved answer from before episode 5 aired.
        assertEquals(listOf(false, true), listOf(5, 6).map { upcoming(it, next = 5, at = 500) })
        assertEquals(true, upcoming(1, date = "2026-12-27"))
        assertEquals(false, upcoming(1, date = "2026-12-26"))
        assertEquals(false, upcoming(1))
    }

    @Test
    fun progressPrefersThePositionOverWatched() {
        assertEquals(0.5f, episodeProgress(50, 100, watched = true))
        assertEquals(1f, episodeProgress(0, 0, watched = true))
        assertNull(episodeProgress(50, 0, watched = false))
        assertNull(episodeProgress(0, 100, watched = false))
    }

    @Test
    fun unknownShowHasNoEpisodes() = assertEquals(emptyList<EpisodeInfo>(), parseAniZip(json, """{"episodes":null}"""))

    @Test
    fun fillsGapsAndKeepsToTheShowsLength() {
        val infos = listOf(EpisodeInfo(1, "One", image = "a"), EpisodeInfo(4, "Four"))
        val stills = listOf(Still("Episode 1 - Other", "b"), Still("Episode 2 - Two", "c"), Still("Trailer", "d"))
        assertEquals(
            listOf(EpisodeInfo(1, "One", image = "a"), EpisodeInfo(2, "Two", image = "c"), EpisodeInfo(3)),
            buildEpisodeList(infos, stills, total = 3, aired = 0),
        )
        assertEquals(4, buildEpisodeList(infos, stills, total = null, aired = 2).size)
        assertEquals(6, buildEpisodeList(infos, stills, total = null, aired = 6).size)
        assertEquals(0, buildEpisodeList(emptyList(), emptyList(), total = null, aired = 0).size)
    }
}
