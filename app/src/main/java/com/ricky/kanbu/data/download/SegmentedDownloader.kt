package com.ricky.kanbu.data.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLong

/** The link stopped working (expired or revoked): get a fresh one from the debrid service and carry on. */
class LinkExpiredException(code: Int) : IOException("The download link expired (HTTP $code)")

/** The server refused more connections: try again with fewer. */
class TooManyConnectionsException(code: Int) : IOException("The server limited connections (HTTP $code)")

/** The link sends something that isn't a video (a web page, JSON, an error message…): nothing is saved. */
class NotVideoException(message: String) : IOException(message)

/**
 * Whether a download is a video, from the server's content type and the file's first bytes. Video containers start
 * with a known signature (MKV/WebM, MP4/MOV, AVI, MPEG-TS, FLV, WMV, MPEG-PS); web pages, JSON and other text are
 * refused even when they claim to be a file.
 */
object VideoCheck {
    fun isVideo(contentType: String?, head: ByteArray): Boolean {
        val type = contentType.orEmpty().lowercase()
        if (type.startsWith("text/") || listOf("html", "json", "xml", "javascript").any { it in type }) return false
        if (looksLikeText(head)) return false
        return hasVideoSignature(head) || type.startsWith("video/")
    }

    fun hasVideoSignature(b: ByteArray): Boolean {
        fun at(offset: Int, vararg bytes: Int) = b.size >= offset + bytes.size && bytes.indices.all { b[offset + it] == bytes[it].toByte() }
        fun ascii(offset: Int, s: String) = at(offset, *s.map { it.code }.toIntArray())
        return at(0, 0x1A, 0x45, 0xDF, 0xA3) ||                                        // MKV, WebM (EBML)
            listOf("ftyp", "moov", "mdat", "free", "wide").any { ascii(4, it) } ||      // MP4, M4V, MOV, 3GP
            (ascii(0, "RIFF") && ascii(8, "AVI ")) ||                                  // AVI
            at(0, 0x47) ||                                                             // MPEG-TS (sync byte)
            (b.size >= 5 && b[4] == 0x47.toByte()) ||                                  // Blu-ray M2TS (timestamp, then sync)
            ascii(0, "FLV") ||                                                         // FLV
            at(0, 0x30, 0x26, 0xB2, 0x75, 0x8E, 0x66, 0xCF, 0x11) ||                  // WMV, ASF
            at(0, 0x00, 0x00, 0x01, 0xBA)                                              // MPEG-PS (VOB, MPG)
    }

    /** Mostly printable characters at the start: a page, JSON or an error message, not a video. */
    private fun looksLikeText(b: ByteArray): Boolean {
        if (b.isEmpty()) return false
        val printable = b.count { val c = it.toInt() and 0xFF; c in 0x20..0x7E || c == 0x09 || c == 0x0A || c == 0x0D }
        return printable == b.size && (b[0] == '<'.code.toByte() || b[0] == '{'.code.toByte() || b[0] == '['.code.toByte() || printable >= 12)
    }
}

/**
 * Kanbu's download engine: one file fetched over several connections at once, each taking its own byte range
 * (the way IDM does it), written straight into place in the file. Progress is saved next to the file
 * ("name.parts") every second, so a pause, a dropped connection or a closed app carries on where it stopped.
 * Servers that don't do byte ranges get a single connection (and start over on resume).
 *
 * Built to grow: later sources (site streams, other hosts) plug in above this, and parts could be re-split
 * when one finishes early.
 */
class SegmentedDownloader(private val http: OkHttpClient, private val json: Json) {

    /** [connections] is how many the server is currently allowing (it can drop below what was asked for). */
    data class Progress(val downloaded: Long, val total: Long, val connections: Int = 0)

    /**
     * How many parts may download at once. Servers often cap connections per address (some at 2): a part that's refused
     * gives up its slot, the cap drops by one, and the part waits its turn instead of failing the download.
     */
    private class Gate(start: Int) {
        @Volatile var allowed = start
            private set
        private var active = 0
        private val lock = Any()

        suspend fun enter() {
            while (true) {
                synchronized(lock) { if (active < allowed) { active++; return } }
                delay(250)
            }
        }

        fun leave() = synchronized(lock) { active-- }

        /** False when already down to one connection: then the refusal is real and the download stops. */
        fun shrink(): Boolean = synchronized(lock) {
            if (allowed <= 1) return false
            allowed = (allowed - 1).coerceAtLeast(1)
            true
        }
    }

    @Serializable
    private data class Part(val start: Long, val end: Long, var pos: Long)

    /** [end] is inclusive; -1 means "until the server stops" (size unknown). */
    @Serializable
    private data class State(val total: Long, val ranges: Boolean, val parts: List<Part>)

    /**
     * Downloads [url] into [file] with up to [connections] at once, calling [onProgress] about once a second.
     * Returns when the file is complete; throws [LinkExpiredException], [TooManyConnectionsException] or another
     * IOException when it can't go on (progress so far is kept for the next try).
     */
    suspend fun download(
        url: String,
        file: File,
        connections: Int,
        /** Refuse anything that isn't a video (see [VideoCheck]); off only for tests on plain test files. */
        requireVideo: Boolean = true,
        onProgress: (Progress) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val scheme = url.substringBefore("://", "").lowercase()
        if (scheme != "https" && scheme != "http") throw NotVideoException("Only web links can be downloaded")
        val stateFile = File(file.path + ".parts")
        var state = if (stateFile.exists() && file.exists()) runCatching { json.decodeFromString<State>(stateFile.readText()) }.getOrNull() else null
        if (state == null) {
            val (total, ranges) = probe(url, requireVideo)
            file.parentFile?.mkdirs()
            RandomAccessFile(file, "rw").use { it.setLength(if (total > 0) total else 0) }
            state = State(total, ranges, plan(total, ranges, connections))
            save(stateFile, state)
        } else if (!state.ranges) {
            // Without byte ranges there's no carrying on: start that single part again.
            state.parts.forEach { it.pos = it.start }
        }
        val current = state
        val written = AtomicLong(current.parts.sumOf { it.pos - it.start })
        val gate = Gate(connections.coerceIn(1, MAX_CONNECTIONS))
        coroutineScope {
            val ticker = launch {
                while (isActive) {
                    delay(1000)
                    save(stateFile, current)
                    onProgress(Progress(written.get(), current.total, gate.allowed))
                }
            }
            try {
                current.parts.filter { it.end < 0 || it.pos <= it.end }
                    .map { part -> async { fetchPart(url, file, part, current.ranges, written, gate) } }
                    .awaitAll()
            } finally {
                ticker.cancel()
                save(stateFile, current)
            }
        }
        stateFile.delete()
        val size = file.length()
        onProgress(Progress(size, size, gate.allowed))
    }

    /** Size and whether the server serves byte ranges, from a one-byte range request (retried on dropped connections). */
    private suspend fun probe(url: String, requireVideo: Boolean): Pair<Long, Boolean> {
        var attempt = 0
        while (true) {
            try {
                return probeOnce(url, requireVideo)
            } catch (e: LinkExpiredException) {
                throw e
            } catch (e: TooManyConnectionsException) {
                throw e
            } catch (e: NotVideoException) {
                throw e
            } catch (e: IOException) {
                if (++attempt >= 3) throw e
                delay(1000L * attempt)
            }
        }
    }

    /**
     * Asks for the first [HEAD_BYTES] bytes: the reply says the size and whether byte ranges work, and the bytes
     * themselves (with the content type) say whether it's really a video.
     */
    private fun probeOnce(url: String, requireVideo: Boolean): Pair<Long, Boolean> {
        http.newCall(request(url).header("Range", "bytes=0-${HEAD_BYTES - 1}").build()).execute().use { r ->
            fail(r)
            val body = r.body ?: throw IOException("Empty response")
            val head = body.byteStream().readNBytesCompat(HEAD_BYTES)
            if (requireVideo && !VideoCheck.isVideo(r.header("Content-Type"), head)) {
                val type = r.header("Content-Type")?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() } ?: "unknown content"
                throw NotVideoException("This link isn't a video (the server sent $type)")
            }
            if (r.code == 206) {
                val total = r.header("Content-Range")?.substringAfter('/')?.trim()?.toLongOrNull() ?: -1L
                return total to (total > 0)
            }
            return body.contentLength() to false
        }
    }

    /** Up to [n] bytes from the start of a stream (fewer if it ends first). */
    private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
        val out = ByteArray(n)
        var read = 0
        while (read < n) {
            val got = read(out, read, n - read)
            if (got < 0) break
            read += got
        }
        return out.copyOf(read)
    }

    /** Equal parts, none smaller than [MIN_PART]; one part when ranges aren't possible. */
    private fun plan(total: Long, ranges: Boolean, connections: Int): List<Part> {
        if (!ranges || total <= 0) return listOf(Part(0, if (total > 0) total - 1 else -1, 0))
        val count = connections.coerceIn(1, MAX_CONNECTIONS).coerceAtMost((total / MIN_PART).toInt().coerceAtLeast(1))
        val size = total / count
        return (0 until count).map { i ->
            val start = i * size
            val end = if (i == count - 1) total - 1 else start + size - 1
            Part(start, end, start)
        }
    }

    /**
     * One part, taking a connection slot from [gate] while it downloads. Dropped connections are retried
     * (5 tries, waiting a little longer each time); a "too many connections" refusal shrinks the gate and waits
     * for a free slot instead.
     */
    private suspend fun fetchPart(url: String, file: File, part: Part, ranges: Boolean, written: AtomicLong, gate: Gate) {
        var attempt = 0
        while (true) {
            gate.enter()
            try {
                fetchOnce(url, file, part, ranges, written)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkExpiredException) {
                throw e
            } catch (e: TooManyConnectionsException) {
                if (!gate.shrink()) throw e
                delay(1000)
            } catch (e: IOException) {
                // A cancel closes the connection mid-read, which surfaces as an IOException: that's a stop, not a retry.
                currentCoroutineContext().ensureActive()
                if (++attempt >= 5) throw e
                delay(1500L * attempt)
            } finally {
                gate.leave()
            }
        }
    }

    private suspend fun fetchOnce(url: String, file: File, part: Part, ranges: Boolean, written: AtomicLong) {
        if (!ranges && part.pos != part.start) {
            written.addAndGet(-(part.pos - part.start))
            part.pos = part.start
        }
        val request = request(url).apply {
            if (ranges) header("Range", "bytes=${part.pos}-${part.end}")
        }.build()
        val call = http.newCall(request)
        // Pausing cancels the coroutine; closing the connection stops a read that's waiting on the network.
        val job = currentCoroutineContext()[kotlinx.coroutines.Job]
        val handle = job?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { r ->
                fail(r)
                // A link that has turned into a web page or an error message: get a fresh one, never write it into the video.
                val type = r.header("Content-Type").orEmpty().lowercase()
                if (type.startsWith("text/") || "json" in type || "html" in type) throw LinkExpiredException(r.code)
                if (ranges && r.code != 206) throw IOException("The server ignored the byte range")
                val body = r.body ?: throw IOException("Empty response")
                RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(part.pos)
                    val input = body.byteStream()
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        val take = if (part.end >= 0) minOf(read.toLong(), part.end - part.pos + 1).toInt() else read
                        raf.write(buffer, 0, take)
                        part.pos += take
                        written.addAndGet(take.toLong())
                        if (part.end >= 0 && part.pos > part.end) break
                    }
                }
            }
        } finally {
            handle?.dispose()
        }
        if (part.end >= 0 && part.pos <= part.end) throw IOException("The connection ended early")
    }

    /**
     * Every request says it's Kanbu: some download servers close the connection on OkHttp's default
     * "okhttp/x.y" identity (Hetzner's test server does), and debrid CDNs may do the same.
     */
    private fun request(url: String) = Request.Builder().url(url).header("User-Agent", USER_AGENT)

    private fun fail(r: Response) {
        if (r.isSuccessful) return
        when (r.code) {
            401, 403, 404, 410 -> throw LinkExpiredException(r.code)
            429, 503, 509 -> throw TooManyConnectionsException(r.code)
            else -> throw IOException("The server returned HTTP ${r.code}")
        }
    }

    private fun save(stateFile: File, state: State) {
        runCatching { stateFile.writeText(json.encodeToString(state)) }
    }

    companion object {
        const val MAX_CONNECTIONS = 8
        const val DEFAULT_CONNECTIONS = 4
        private const val MIN_PART = 4L * 1024 * 1024
        private const val BUFFER = 64 * 1024
        private const val HEAD_BYTES = 16
        private val USER_AGENT = "Kanbu/${com.ricky.kanbu.BuildConfig.VERSION_NAME} (Android)"
    }
}
