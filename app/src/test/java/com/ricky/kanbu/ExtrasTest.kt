package com.ricky.kanbu

import com.ricky.kanbu.data.Song
import com.ricky.kanbu.data.mal.parseNews
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {

    @Test
    fun songTitlesDropNumberAndEpisodeRange() {
        val ed = Song(false, "#1: \"The Real Folk Blues\" by The Seatbelts feat. Mai Yamane (eps 1-12, 14-25)")
        assertEquals("\"The Real Folk Blues\" by The Seatbelts feat. Mai Yamane", ed.cleanText)
        assertEquals("eps 1-12, 14-25", ed.episodes)
        val op = Song(true, "\"Tank!\" by The Seatbelts")
        assertEquals("\"Tank!\" by The Seatbelts", op.cleanText)
        assertNull(op.episodes)
    }

    @Test
    fun parsesMalNewsPage() {
        val html = javaClass.classLoader!!.getResource("mal_news.html")!!.readText()
        val news = parseNews(html)
        assertTrue("expected several articles, got ${news.size}", news.size >= 3)
        val first = news.first()
        assertEquals("Sample Anime & Manga Releases for October", first.title)
        assertEquals("https://myanimelist.net/news/1000001", first.url)
        assertTrue(first.excerpt.startsWith("Here are the sample releases"))
        assertTrue(first.date.startsWith("Oct 10, 2023"))
        assertTrue(first.image!!.startsWith("https://cdn.myanimelist.net/"))
    }
}
