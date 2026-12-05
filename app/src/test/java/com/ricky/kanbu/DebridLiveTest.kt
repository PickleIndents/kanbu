package com.ricky.kanbu

import com.ricky.kanbu.data.debrid.AddResult
import com.ricky.kanbu.data.debrid.AllDebridClient
import com.ricky.kanbu.data.debrid.DebridFile
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Calls AllDebrid with its public demo API key, which answers with fixed sample data.
 * Skipped unless run with -Pkanbu.liveTests=true.
 */
class DebridLiveTest {
    private val client = AllDebridClient(
        OkHttpClient(),
        Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; isLenient = true },
        "staticDemoApikeyPrem",
    )

    private fun live() = assumeTrue(System.getProperty("kanbu.liveTests") == "true")

    @Test
    fun allDebridDemoAccount() = runBlocking {
        live()
        val user = client.user()
        assertEquals("demoUserPremium", user.name)
        assertTrue(user.premium)

        val items = client.items()
        assertTrue(items.isNotEmpty())
        val ready = items.first { it.ready }
        val downloading = items.first { !it.ready }
        assertTrue(downloading.progress in 0.01f..0.99f)

        // The demo returns a nested file tree; it should come back flattened.
        val files = client.files(ready)
        assertTrue("files: $files", files.size >= 2)
        assertTrue(files.all { it.ref.startsWith("https://") })

        val url = client.streamUrl(DebridFile("a.mkv", 0, "https://example.com/a.mkv"))
        assertTrue(url.startsWith("https://"))

        val added = client.add("https://example.com/a.mkv")
        assertTrue(added is AddResult.Unlocked)
    }
}
