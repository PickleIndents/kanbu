package com.ricky.kanbu

import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.CharacterRole
import com.ricky.kanbu.data.jikan.JikanList
import com.ricky.kanbu.data.jikan.JikanSingle
import com.ricky.kanbu.data.mal.MalAnime
import com.ricky.kanbu.data.mal.MalListPage
import com.ricky.kanbu.data.mal.toAnime
import com.ricky.kanbu.ui.components.progressText
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Payload shapes follow docs.api.jikan.moe and myanimelist.net/apiconfig/references/api/v2. */
class ParsingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        isLenient = true
    }

    @Test
    fun jikanAnimeList() {
        val body = """
            {"pagination":{"last_visible_page":10,"has_next_page":true},
             "data":[{"mal_id":52991,"url":"x","title":"Sousou no Frieren","title_english":"Frieren: Beyond Journey's End",
               "images":{"jpg":{"image_url":"https://cdn.myanimelist.net/a.jpg","large_image_url":"https://cdn.myanimelist.net/a-l.jpg"}},
               "type":"TV","episodes":28,"status":"Finished Airing","airing":false,"score":9.3,"rank":1,"members":1000000,
               "synopsis":"Elf mage.","season":"fall","year":2023,
               "broadcast":{"day":"Fridays","time":"23:00","timezone":"Asia/Tokyo","string":"Fridays at 23:00 (JST)"},
               "genres":[{"mal_id":2,"type":"anime","name":"Adventure","url":"x"}],
               "studios":[{"mal_id":11,"type":"anime","name":"Madhouse","url":"x"}]},
              {"mal_id":1,"title":"No extras","images":null,"episodes":null,"score":null,"genres":[]}]}
        """.trimIndent()
        val list = json.decodeFromString<JikanList<Anime>>(body)
        assertEquals(2, list.data.size)
        assertTrue(list.pagination!!.hasNextPage)
        val frieren = list.data[0]
        assertEquals("https://cdn.myanimelist.net/a-l.jpg", frieren.imageUrl)
        assertEquals(28, frieren.episodes)
        assertEquals("Madhouse", frieren.studios.single().name)
        assertNull(list.data[1].imageUrl)
        assertNull(list.data[1].episodes)
    }

    @Test
    fun jikanSingleAndCharacters() {
        val single = json.decodeFromString<JikanSingle<Anime>>("""{"data":{"mal_id":5,"title":"Bebop","airing":true}}""")
        assertEquals(5, single.data.malId)
        assertTrue(single.data.airing)

        val chars = json.decodeFromString<JikanList<CharacterRole>>(
            """{"data":[{"character":{"mal_id":184947,"name":"Frieren","images":{"jpg":{"image_url":"https://c/f.jpg"}}},
                "role":"Main","favorites":1,
                "voice_actors":[{"person":{"mal_id":1,"name":"Tanezaki, Atsumi"},"language":"Japanese"}]}]}"""
        )
        val role = chars.data.single()
        assertEquals("Frieren", role.character.name)
        assertEquals("https://c/f.jpg", role.character.imageUrl)
        assertEquals("Tanezaki, Atsumi", role.voiceActors.single().person.name)
    }

    @Test
    fun malListPageWithPaging() {
        val page = json.decodeFromString<MalListPage>(
            """{"data":[{"node":{"id":52991,"title":"Sousou no Frieren","main_picture":{"medium":"m","large":"l"},
                 "num_episodes":28,"media_type":"tv","status":"finished_airing"},
                 "list_status":{"status":"completed","score":10,"num_episodes_watched":28,"is_rewatching":false,"updated_at":"2024-03-23T00:00:00+00:00"}}],
               "paging":{"next":"https://api.myanimelist.net/v2/users/@me/animelist?offset=1000"}}"""
        )
        val item = page.data.single()
        assertEquals("completed", item.listStatus.status)
        assertEquals(28, item.listStatus.watched)
        assertEquals("l", item.node.mainPicture?.large)
        assertTrue(page.paging?.next!!.contains("offset=1000"))
    }

    @Test
    fun malAnimeMapsToAppModel() {
        val mal = json.decodeFromString<MalAnime>(
            """{"id":59978,"title":"Sousou no Frieren 2nd Season","main_picture":{"medium":"m","large":"l"},
               "alternative_titles":{"synonyms":[],"en":"Frieren Season 2","ja":"x"},"mean":9.1,"media_type":"tv",
               "status":"currently_airing","num_episodes":0,"start_season":{"year":2026,"season":"winter"},
               "broadcast":{"day_of_the_week":"friday","start_time":"23:00"},
               "genres":[{"id":2,"name":"Adventure"}],"recommendations":[{"node":{"id":1,"title":"Mushishi"},"num_recommendations":3}]}"""
        )
        val anime = mal.toAnime()
        assertEquals("TV", anime.type)
        assertNull(anime.episodes) // MAL uses 0 for "unknown"
        assertTrue(anime.airing)
        assertEquals("Currently Airing", anime.status)
        assertEquals("Fridays at 23:00 (JST)", anime.broadcast?.string)
        assertEquals("Frieren Season 2", anime.titleEnglish)
        assertEquals("l", anime.imageUrl)
        assertEquals(1, mal.recommendations.single().node.id)
    }

    @Test
    fun titleLanguages() {
        val t = com.ricky.kanbu.data.Titles("Sousou no Frieren", "Frieren: Beyond Journey's End", "葬送のフリーレン")
        assertEquals("Frieren: Beyond Journey's End", t.pick(com.ricky.kanbu.data.TitleLanguage.ENGLISH))
        assertEquals("葬送のフリーレン", t.pick(com.ricky.kanbu.data.TitleLanguage.NATIVE))
        assertEquals(3, t.all().size)
        assertTrue(t.matches("frieren") && t.matches("フリーレン"))
        // Missing versions fall back to romaji, and duplicates are dropped.
        val onlyRomaji = com.ricky.kanbu.data.Titles("Gintama", null, "")
        assertEquals("Gintama", onlyRomaji.pick(com.ricky.kanbu.data.TitleLanguage.ENGLISH))
        assertEquals("Gintama", onlyRomaji.pick(com.ricky.kanbu.data.TitleLanguage.NATIVE))
        assertEquals(1, com.ricky.kanbu.data.Titles("Naruto", "Naruto", null).all().size)
    }

    @Test
    fun malListCarriesAlternativeTitles() {
        val page = json.decodeFromString<MalListPage>(
            """{"data":[{"node":{"id":52991,"title":"Sousou no Frieren","alternative_titles":{"synonyms":[],"en":"Frieren: Beyond Journey's End","ja":"葬送のフリーレン"}},
               "list_status":{"status":"watching","score":0,"num_episodes_watched":3}}]}"""
        )
        val node = page.data.single().node
        assertEquals("葬送のフリーレン", node.alternativeTitles?.ja)
        assertEquals("Frieren: Beyond Journey's End", node.alternativeTitles?.en)
    }

    @Test
    fun levels() {
        val start = com.ricky.kanbu.data.Level.from(0)
        assertEquals(1, start.level); assertEquals("Newcomer", start.rank); assertEquals(53, start.xpForLevel)
        // Exactly enough XP for level 2 rolls over to 0/56.
        val two = com.ricky.kanbu.data.Level.from(53)
        assertEquals(2, two.level); assertEquals(0, two.xpIntoLevel)
        // 890 episodes, 60 completed, 5 notes, 1 favorite (the numbers in AnYme's screenshot)
        val xp = com.ricky.kanbu.data.Level.xpOf(890, 60, 5, 1)
        val l = com.ricky.kanbu.data.Level.from(xp)
        assertTrue(l.level in 10..30 && l.xpIntoLevel < l.xpForLevel)
    }

    @Test
    fun compactNumbers() {
        val f: (Int) -> String = { com.ricky.kanbu.ui.components.compactNumber(it) }
        assertEquals("950", f(950)); assertEquals("1.2k", f(1234)); assertEquals("12k", f(12345)); assertEquals("2.4M", f(2_400_000))
        assertEquals("1k", f(1000))
    }

    @Test
    fun progressLabel() {
        assertEquals("7/12 (58%)", progressText(7, 12))
        assertEquals("3/?", progressText(3, null))
        assertEquals("0/?", progressText(0, 0))
    }
}
