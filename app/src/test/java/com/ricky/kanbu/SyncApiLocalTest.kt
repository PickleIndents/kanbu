package com.ricky.kanbu

import com.ricky.kanbu.data.local.ANILIST_CHARACTER_OFFSET
import com.ricky.kanbu.data.sync.SyncApi
import com.ricky.kanbu.data.sync.SyncFavorite
import com.ricky.kanbu.data.sync.SyncHttpException
import com.ricky.kanbu.data.sync.SyncNote
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * End-to-end test of the sync client against a local kanbu-sync Worker started with DEV_FAKE_MAL=1:
 *   npx wrangler dev --local --port 8799 --var DEV_FAKE_MAL:1
 *   gradlew testDebugUnitTest -Pkanbu.syncTestUrl=http://127.0.0.1:8799
 * Skipped when kanbu.syncTestUrl isn't set. Never point it at the production server.
 */
class SyncApiLocalTest {

    private val baseUrl: String? = System.getProperty("kanbu.syncTestUrl")?.takeIf { it.isNotBlank() }
    private val api by lazy {
        SyncApi(OkHttpClient(), Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; isLenient = true }, baseUrl!!)
    }

    @Test
    fun fullSyncRoundTrip() = runBlocking {
        assumeTrue(baseUrl != null)
        assertTrue(api.health())

        // Two devices for the same (fake) MAL user, one device for another user.
        val malId = (100_000..999_999).random()
        val phone = api.signIn("dev:$malId:tester", "Phone").token
        val tablet = api.signIn("dev:$malId:tester", "Tablet").token
        val other = api.signIn("dev:${malId + 1}:someone", "Other").token

        val t0 = System.currentTimeMillis()
        val aniListChar = ANILIST_CHARACTER_OFFSET + 176754 // Frieren on AniList
        val pushed = api.push(
            phone,
            notes = listOf(SyncNote(52991, 3, "Sousou no Frieren", "Great episode", t0, false)),
            favorites = listOf(SyncFavorite(aniListChar, 52991, "Sousou no Frieren", "Frieren", "https://s4.anilist.co/x.png", t0, false)),
        )
        assertEquals(2, pushed.applied)

        // The tablet sees both, starting from cursor 0.
        val first = api.pull(tablet, 0)
        assertEquals("Great episode", first.notes.single().text)
        assertEquals(aniListChar, first.favorites.single().characterId)
        assertFalse(first.hasMore)

        // An older edit loses; a newer edit and a deletion win.
        api.push(tablet, listOf(SyncNote(52991, 3, "Sousou no Frieren", "Stale text", t0 - 10_000, false)), emptyList())
        assertEquals("Great episode", api.pull(phone, 0).notes.single().text)
        api.push(tablet, listOf(SyncNote(52991, 3, "Sousou no Frieren", "Edited on tablet", t0 + 1_000, false)), emptyList())
        api.push(phone, emptyList(), listOf(SyncFavorite(aniListChar, 52991, "Sousou no Frieren", "Frieren", null, t0 + 2_000, true)))

        val delta = api.pull(phone, first.cursor)
        assertEquals("Edited on tablet", delta.notes.single().text)
        assertTrue(delta.favorites.single().deleted)

        // Other users never see this user's data.
        val otherPull = api.pull(other, 0)
        assertTrue(otherPull.notes.isEmpty() && otherPull.favorites.isEmpty())

        // Top favourites counts live favourites across users.
        api.push(other, emptyList(), listOf(SyncFavorite(aniListChar + 1, 52991, "Sousou no Frieren", "Fern", null, t0, false)))
        val top = api.topFavorites(other, 25)
        assertTrue(top.any { it.characterId == aniListChar + 1 && it.favoritedBy >= 1 })

        // Export, then delete the account: the session stops working everywhere.
        assertTrue(api.export(phone).contains("Edited on tablet"))
        api.deleteAccount(phone)
        try {
            api.pull(tablet, 0)
            fail("tablet session should be gone after account deletion")
        } catch (e: SyncHttpException) {
            assertEquals(401, e.code)
        }
        api.deleteAccount(other)
    }

    @Test
    fun badSessionIs401() = runBlocking {
        assumeTrue(baseUrl != null)
        try {
            api.pull("not-a-real-token", 0)
            fail("expected 401")
        } catch (e: SyncHttpException) {
            assertEquals(401, e.code)
        }
    }

    @Test
    fun negativeCharacterIdsAreRejected() = runBlocking {
        // Why the app moved AniList characters to ANILIST_CHARACTER_OFFSET + id.
        assumeTrue(baseUrl != null)
        val token = api.signIn("dev:${(100_000..999_999).random()}:neg", "Test").token
        try {
            api.push(token, emptyList(), listOf(SyncFavorite(-5, 1, "x", "x", null, System.currentTimeMillis(), false)))
            fail("expected 400")
        } catch (e: SyncHttpException) {
            assertEquals(400, e.code)
        } finally {
            api.deleteAccount(token)
        }
    }
}
