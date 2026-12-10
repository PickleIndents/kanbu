package com.ricky.kanbu

import com.ricky.kanbu.data.download.NotVideoException
import com.ricky.kanbu.data.download.SegmentedDownloader
import com.ricky.kanbu.data.download.VideoCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * The download engine against real public test files (speed-test servers meant for this). Skipped unless run with
 * -Pkanbu.liveTests=true, so normal builds don't depend on the network:
 *   gradlew :app:testReleaseUnitTest --tests com.ricky.kanbu.DownloaderLiveTest -Pkanbu.liveTests=true
 */
class DownloaderLiveTest {
    private val live = System.getProperty("kanbu.liveTests") == "true"
    private val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
    private val engine = SegmentedDownloader(http, Json { ignoreUnknownKeys = true })

    /** Hetzner's 100 MB test file: serves byte ranges. */
    private val ranged = "https://ash-speed.hetzner.com/100MB.bin"
    /** Cloudflare's speed-test download: no byte ranges, so one connection. */
    private val noRanges = "https://speed.cloudflare.com/__down?bytes=3000000"

    private fun sha(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
    private fun shaOf(url: String) = http.newCall(Request.Builder().url(url).header("User-Agent", "Kanbu-test").build()).execute().use {
        MessageDigest.getInstance("SHA-256").digest(it.body!!.bytes())
    }
    private fun tempFile(name: String) = File(System.getProperty("java.io.tmpdir"), "kanbu-test-$name-${System.nanoTime()}.bin")

    @Test
    fun fourConnectionsGiveTheSameBytes() = runBlocking {
        assumeTrue(live)
        val file = tempFile("parallel")
        try {
            var lastTotal = 0L
            engine.download(ranged, file, connections = 4, requireVideo = false) { lastTotal = it.total }
            assertEquals(104_857_600L, file.length())
            assertEquals(104_857_600L, lastTotal)
            assertFalse("progress file left behind", File(file.path + ".parts").exists())
            assertArrayEquals(shaOf(ranged), sha(file))
        } finally {
            file.delete(); File(file.path + ".parts").delete()
        }
    }

    @Test
    fun pausedHalfwayThenResumedIsStillExact() = runBlocking {
        assumeTrue(live)
        val file = tempFile("resume")
        try {
            // Start, stop after a moment (like Pause), check progress was saved, then carry on.
            var soFar = 0L
            val job = launch { engine.download(ranged, file, connections = 4, requireVideo = false) { soFar = it.downloaded } }
            // Pause once a real chunk has arrived (or after 15 s), so resuming has to carry on from the middle.
            val until = System.currentTimeMillis() + 15_000
            while (soFar < 1_000_000 && job.isActive && System.currentTimeMillis() < until) delay(50)
            println("Paused at $soFar bytes")
            job.cancel()
            job.join()
            val parts = File(file.path + ".parts")
            assertTrue("progress saved on pause", parts.exists())
            println("Saved progress after pause: ${parts.readText().take(300)}")

            var resumedFrom = -1L
            engine.download(ranged, file, connections = 4, requireVideo = false) { if (resumedFrom < 0) resumedFrom = it.downloaded }
            println("First progress after resume: $resumedFrom bytes")
            assertEquals(104_857_600L, file.length())
            assertFalse(parts.exists())
            assertArrayEquals(shaOf(ranged), sha(file))
        } finally {
            file.delete(); File(file.path + ".parts").delete()
        }
    }

    @Test
    fun serverWithoutRangesUsesOneConnection() = runBlocking {
        assumeTrue(live)
        val file = tempFile("single")
        try {
            engine.download(noRanges, file, connections = 4, requireVideo = false) {}
            assertEquals(3_000_000L, file.length())
        } finally {
            file.delete(); File(file.path + ".parts").delete()
        }
    }

    /** A real MP4 (w3schools' Big Buck Bunny clip, 788 KB) downloads with the video check on. */
    @Test
    fun realVideoIsAccepted() = runBlocking {
        assumeTrue(live)
        val url = "https://www.w3schools.com/html/mov_bbb.mp4"
        val file = tempFile("video")
        try {
            engine.download(url, file, connections = 4) {}
            assertEquals(788_493L, file.length())
            assertArrayEquals(shaOf(url), sha(file))
        } finally {
            file.delete(); File(file.path + ".parts").delete()
        }
    }

    @Test
    fun webPageJsonAndRandomBytesAreRefused() = runBlocking {
        assumeTrue(live)
        for (url in listOf("https://example.com/", "https://httpbin.org/json", ranged)) {
            val file = tempFile("refused")
            try {
                engine.download(url, file, connections = 4) {}
                fail("$url should have been refused")
            } catch (e: NotVideoException) {
                println("Refused $url: ${e.message}")
                assertFalse("nothing saved for $url", file.exists())
            } finally {
                file.delete(); File(file.path + ".parts").delete()
            }
        }
    }
}

/** The signature check on its own, no network. */
class VideoCheckTest {
    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
    private fun ascii(s: String) = s.toByteArray()

    @Test
    fun videoContainersPass() {
        assertTrue(VideoCheck.isVideo("application/octet-stream", bytes(0x1A, 0x45, 0xDF, 0xA3, 0x01, 0, 0, 0)))          // MKV
        assertTrue(VideoCheck.isVideo("application/octet-stream", bytes(0, 0, 0, 0x20) + ascii("ftypisom")))           // MP4
        assertTrue(VideoCheck.isVideo(null, ascii("RIFF") + bytes(0, 0, 0, 0) + ascii("AVI LIST")))                       // AVI
        assertTrue(VideoCheck.isVideo("video/mp2t", bytes(0x47, 0x40, 0x11, 0x10, 0x00)))                                // TS
        assertTrue(VideoCheck.isVideo(null, bytes(0x30, 0x26, 0xB2, 0x75, 0x8E, 0x66, 0xCF, 0x11)))                      // WMV
    }

    @Test
    fun pagesJsonAndUnknownBytesFail() {
        assertFalse(VideoCheck.isVideo("text/html", ascii("<!doctype html><html>")))
        assertFalse(VideoCheck.isVideo("application/json", ascii("{\"error\":\"expired\"}")))
        assertFalse(VideoCheck.isVideo("application/octet-stream", ascii("<html><body>Login</body></html>")))   // lies about its type
        assertFalse(VideoCheck.isVideo("application/octet-stream", ascii("Link expired, please refresh")))
        assertFalse(VideoCheck.isVideo("application/zip", bytes(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)))                  // ZIP
        assertFalse(VideoCheck.isVideo("application/x-subrip", ascii("1\n00:00:01,000 --> 00:00:02,000")))            // subtitles
    }
}
