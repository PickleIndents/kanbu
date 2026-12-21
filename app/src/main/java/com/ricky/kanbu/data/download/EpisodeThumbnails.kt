package com.ricky.kanbu.data.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.os.Build
import com.ricky.kanbu.data.local.DownloadTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Pictures for finished downloads: a frame from the episode itself, made once and kept in the app's cache. */
class EpisodeThumbnails(context: Context) {
    private val dir = File(context.cacheDir, "download_thumbs")
    /** One at a time: opening several large videos at once is slow and heavy on memory. */
    private val lock = Mutex()
    private val unreadable = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    /** Null when the phone can't read a frame from the file (the show's cover is used instead). */
    suspend fun of(task: DownloadTask): File? = withContext(Dispatchers.IO) {
        val saved = file(task.id)
        if (saved.exists()) return@withContext saved
        lock.withLock {
            if (saved.exists()) return@withLock saved
            if (task.id in unreadable || !File(task.filePath).exists()) return@withLock null
            val frame = runCatching { frame(task.filePath) }.getOrNull()
            if (frame == null) { unreadable += task.id; return@withLock null }
            runCatching {
                dir.mkdirs()
                // Written aside first, so a half-written picture is never shown.
                val part = File(dir, "${task.id}.part")
                part.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                check(part.renameTo(saved))
                saved
            }.getOrNull()
        }
    }

    fun delete(id: Long) { file(id).delete() }

    private fun file(id: Long) = File(dir, "$id.jpg")

    private fun frame(path: String): Bitmap? {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(path)
            val length = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            var first: Bitmap? = null
            // Past the opening; further on when that lands on a black or blank frame.
            for (part in listOf(0.25, 0.4, 0.6)) {
                val at = (length * part * 1000).toLong()
                val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                val bitmap = if (Build.VERSION.SDK_INT >= 27) reader.getScaledFrameAtTime(at, option, WIDTH, HEIGHT)
                    else reader.getFrameAtTime(at, option)?.let { Bitmap.createScaledBitmap(it, WIDTH, WIDTH * it.height / it.width.coerceAtLeast(1), true) }
                if (bitmap == null) continue
                if (!isBlank(bitmap)) return bitmap
                if (first == null) first = bitmap
            }
            return first
        } finally {
            reader.release()
        }
    }

    /** Nearly one flat colour. */
    private fun isBlank(b: Bitmap): Boolean {
        var low = 255
        var high = 0
        for (y in 1..8) for (x in 1..8) {
            val c = b.getPixel(b.width * x / 9, b.height * y / 9)
            val light = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
            low = minOf(low, light)
            high = maxOf(high, light)
        }
        return high - low < 24
    }

    private companion object {
        const val WIDTH = 480
        const val HEIGHT = 270
    }
}
