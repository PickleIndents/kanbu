package com.ricky.kanbu.data.download

import android.content.Context
import android.os.Environment
import androidx.core.content.ContextCompat
import com.ricky.kanbu.data.debrid.DebridFile
import com.ricky.kanbu.data.debrid.DebridManager
import com.ricky.kanbu.data.debrid.DebridService
import com.ricky.kanbu.data.debrid.Prepared
import com.ricky.kanbu.data.local.DownloadDao
import com.ricky.kanbu.data.local.DownloadTask
import com.ricky.kanbu.data.search.EpisodeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Kanbu's downloads: a queue of episodes fetched from debrid services by [SegmentedDownloader], [MAX_PARALLEL] at a time,
 * kept going by [DownloadService] while the app is closed. Debrid links expire, so a link that stops working is fetched
 * again from the service (same torrent, same file) and the download carries on.
 */
class Downloads(
    private val context: Context,
    http: OkHttpClient,
    json: Json,
    private val debrid: DebridManager,
    private val dao: DownloadDao,
) {
    /** Live numbers for a running download; [bytesPerSecond] is averaged over the last few seconds. */
    data class Live(val downloaded: Long, val total: Long, val bytesPerSecond: Long)

    private val engine = SegmentedDownloader(
        http.newBuilder().readTimeout(60, TimeUnit.SECONDS).retryOnConnectionFailure(true).build(),
        json,
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<Long, Job>()
    /** Downloads being paused or deleted: their cancellation isn't a failure. */
    private val stopping = ConcurrentHashMap<Long, String>()
    private val pumpLock = Mutex()

    private val _live = MutableStateFlow<Map<Long, Live>>(emptyMap())
    val live: StateFlow<Map<Long, Live>> = _live.asStateFlow()

    val all: Flow<List<DownloadTask>> = dao.observeAll()

    val thumbnails = EpisodeThumbnails(context)

    init {
        // A fresh start: anything that was running when the app last closed waits for Resume.
        scope.launch { dao.pauseInterrupted() }
    }

    /** Where episodes go: Kanbu's own folder in the phone's Movies storage (no permission needed; removed with the app). */
    fun folder(): File = (context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: File(context.filesDir, "downloads"))

    /** Queues an episode from a debrid service; [url] is the link the service just gave for [file]. */
    suspend fun enqueue(animeId: Int, animeTitle: String, episode: Int, service: DebridService, source: EpisodeSource, file: DebridFile, url: String): Long {
        // Only video files: never a batch's subtitles, samples' text, archives or anything else the torrent holds.
        if (!file.isVideo) throw NotVideoException("${file.name} isn't a video file, so it wasn't downloaded")
        val scheme = url.substringBefore("://", "").lowercase()
        if (scheme != "https" && scheme != "http") throw NotVideoException("${service.label} didn't give a download link")
        val dir = File(folder(), safeName(animeTitle).ifBlank { "Anime" })
        val target = uniqueFile(dir, safeName(file.name).ifBlank { "Episode $episode.mkv" })
        val id = dao.insert(
            DownloadTask(
                animeId = animeId, animeTitle = animeTitle, episode = episode,
                fileName = target.name, filePath = target.path,
                service = service.name, magnet = source.magnet, infoHash = source.infoHash,
                sourceFileName = file.name, fileRef = file.ref, url = url,
                totalBytes = file.size, downloadedBytes = 0, connections = SegmentedDownloader.DEFAULT_CONNECTIONS,
                status = DownloadTask.STATUS_QUEUED, error = null, createdAt = System.currentTimeMillis(), finishedAt = null,
            )
        )
        DownloadService.start(context)
        pump()
        return id
    }

    fun pause(id: Long) {
        val job = jobs[id]
        if (job != null) { stopping[id] = PAUSE; job.cancel() }
        else scope.launch { dao.setStatus(id, DownloadTask.STATUS_PAUSED, null) }
    }

    fun pauseAll() = scope.launch {
        jobs.keys.forEach { pause(it) }
        dao.pauseInterrupted()
    }

    /** Resume a paused one, or try a failed one again. */
    fun resume(id: Long) = scope.launch {
        dao.setStatus(id, DownloadTask.STATUS_QUEUED, null)
        DownloadService.start(context)
        pump()
    }

    /** Stops it if running and deletes the file (finished or not). */
    fun delete(id: Long) = scope.launch {
        jobs[id]?.let { stopping[id] = DELETE; it.cancel(); it.join() }
        dao.get(id)?.let { task ->
            File(task.filePath).delete()
            File(task.filePath + ".parts").delete()
            File(task.filePath).parentFile?.takeIf { it.list()?.isEmpty() == true }?.delete()
        }
        thumbnails.delete(id)
        dao.delete(id)
    }

    /** The downloaded file for an episode, if it's finished and still there. */
    suspend fun fileFor(animeId: Int, episode: Int): File? = dao.doneFor(animeId, episode)?.let { File(it.filePath) }?.takeIf { it.exists() }

    /** Starts queued downloads while there's room. */
    private fun pump() = scope.launch {
        pumpLock.withLock {
            val room = MAX_PARALLEL - jobs.size
            if (room <= 0) return@withLock
            dao.queued().filter { !jobs.containsKey(it.id) }.take(room).forEach { start(it) }
        }
    }

    private fun start(task: DownloadTask) {
        val job = scope.launch(start = CoroutineStart.LAZY) { run(task) }
        jobs[task.id] = job
        job.invokeOnCompletion {
            jobs.remove(task.id)
            stopping.remove(task.id)
            _live.update { it - task.id }
            pump()
        }
        job.start()
    }

    private suspend fun run(task: DownloadTask) {
        val id = task.id
        dao.setStatus(id, DownloadTask.STATUS_RUNNING, null)
        var url = task.url
        var connections = task.connections
        var relinked = false
        // Speed over a few seconds' window, so the number doesn't jump around.
        val samples = ArrayDeque<Pair<Long, Long>>()
        var lastSaved = 0L
        val onProgress: (SegmentedDownloader.Progress) -> Unit = { p ->
            val now = System.currentTimeMillis()
            samples.addLast(now to p.downloaded)
            while (samples.size > 5) samples.removeFirst()
            val (t0, b0) = samples.first()
            val speed = if (now > t0) (p.downloaded - b0) * 1000 / (now - t0) else 0L
            val total = if (p.total > 0) p.total else task.totalBytes
            _live.update { it + (id to Live(p.downloaded, total, speed.coerceAtLeast(0))) }
            if (now - lastSaved > 3000) {
                lastSaved = now
                scope.launch { dao.setProgress(id, p.downloaded, total) }
            }
            // The server allowed fewer connections than asked: remember that for next time.
            if (p.connections in 1 until connections) {
                connections = p.connections
                scope.launch { dao.setConnections(id, p.connections) }
            }
        }
        while (true) {
            try {
                if (url.isBlank()) url = relink(task).also { dao.setUrl(id, it) }
                engine.download(url, File(task.filePath), connections, onProgress = onProgress)
                dao.finish(id, File(task.filePath).length(), System.currentTimeMillis())
                DownloadService.notifyFinished(context, task)
                return
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    if (stopping[id] == PAUSE) dao.setStatus(id, DownloadTask.STATUS_PAUSED, null)
                    _live.value[id]?.let { dao.setProgress(id, it.downloaded, it.total) }
                }
                throw e
            } catch (e: LinkExpiredException) {
                if (relinked) return fail(id, "The debrid link stopped working. Try again in a while.")
                relinked = true
                url = try { relink(task) } catch (e2: Exception) { return fail(id, e2.message ?: "Couldn't get a new link") }
                dao.setUrl(id, url)
            } catch (e: NotVideoException) {
                // An expired debrid link can answer with a web page: one fresh link, then give up with the reason.
                if (relinked) return fail(id, e.message ?: "This link isn't a video")
                relinked = true
                url = try { relink(task) } catch (e2: Exception) { return fail(id, e.message ?: "This link isn't a video") }
                dao.setUrl(id, url)
            } catch (e: TooManyConnectionsException) {
                if (connections <= 1) return fail(id, e.message ?: "The service refused the download")
                connections = (connections / 2).coerceAtLeast(1)
                dao.setConnections(id, connections)
            } catch (e: Exception) {
                return fail(id, e.message ?: "The download failed")
            }
        }
    }

    private suspend fun fail(id: Long, message: String) {
        _live.value[id]?.let { dao.setProgress(id, it.downloaded, it.total) }
        dao.setStatus(id, DownloadTask.STATUS_FAILED, message)
    }

    /** A fresh link for the same file: the service still has the torrent (or finds it cached again). */
    private suspend fun relink(task: DownloadTask): String {
        val service = runCatching { DebridService.valueOf(task.service) }.getOrNull() ?: throw IOException("Unknown debrid service")
        if (service !in debrid.connected.value) throw IOException("Sign in to ${service.label} again to finish this download")
        val client = debrid.client(service)
        val ready = client.prepare(task.magnet, task.infoHash) as? Prepared.Ready
            ?: throw IOException("${service.label} doesn't have this file ready any more")
        val file = (ready.files.firstOrNull { it.ref == task.fileRef } ?: ready.files.firstOrNull { it.name == task.sourceFileName })
            ?.takeIf { it.isVideo }
            ?: throw IOException("Couldn't find the video file on ${service.label} any more")
        return client.streamUrl(file)
    }

    companion object {
        const val MAX_PARALLEL = 2
        private const val PAUSE = "pause"
        private const val DELETE = "delete"

        fun safeName(name: String): String = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(120)

        private fun uniqueFile(dir: File, name: String): File {
            var file = File(dir, name)
            var n = 2
            val base = name.substringBeforeLast('.', name)
            val ext = name.substringAfterLast('.', "").let { if (it.isNotEmpty() && it != name) ".$it" else "" }
            while (file.exists() || File(file.path + ".parts").exists()) file = File(dir, "$base ($n)$ext").also { n++ }
            return file
        }

        fun formatBytes(bytes: Long): String = when {
            bytes >= 1L shl 30 -> "%.2f GB".format(bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
            bytes >= 1L shl 10 -> "%.0f KB".format(bytes / (1L shl 10).toDouble())
            else -> "$bytes B"
        }

        fun formatEta(remaining: Long, bytesPerSecond: Long): String? {
            if (bytesPerSecond <= 0 || remaining <= 0) return null
            val s = remaining / bytesPerSecond
            return when {
                s >= 3600 -> "${s / 3600}h ${(s % 3600) / 60}m left"
                s >= 60 -> "${s / 60}m ${s % 60}s left"
                else -> "${s}s left"
            }
        }
    }
}
