package com.ricky.kanbu.data.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ricky.kanbu.MainActivity
import com.ricky.kanbu.R
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.local.DownloadTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps downloads going with the app closed: a foreground service with one ongoing notification (the download in
 * front, its speed and time left, and how many more are waiting), with Pause all. Stops itself when nothing is
 * running or queued.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val downloads = appContainer().downloads
        ensureChannel(this)
        ServiceCompat.startForeground(
            this, ONGOING_ID, ongoing(this, "Preparing download…", null, 0, 0, null),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (intent?.action == ACTION_PAUSE_ALL) downloads.pauseAll()
        if (watching == null) watching = scope.launch {
            combine(downloads.all, downloads.live) { tasks, live -> tasks to live }.collect { (tasks, live) ->
                val running = tasks.filter { it.status == DownloadTask.STATUS_RUNNING }
                val queued = tasks.count { it.status == DownloadTask.STATUS_QUEUED }
                if (running.isEmpty() && queued == 0) {
                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@collect
                }
                val front = running.firstOrNull()
                val l = front?.let { live[it.id] }
                val title = front?.let { "${it.animeTitle} · Episode ${it.episode}" } ?: "Waiting to download"
                val text = l?.let {
                    listOfNotNull(
                        if (it.total > 0) "${it.downloaded * 100 / it.total}%" else Downloads.formatBytes(it.downloaded),
                        "${Downloads.formatBytes(it.bytesPerSecond)}/s",
                        Downloads.formatEta(it.total - it.downloaded, it.bytesPerSecond),
                    ).joinToString(" · ")
                }
                val more = (running.size - 1) + queued
                notify(ongoing(this@DownloadService, title, text, l?.downloaded ?: 0, l?.total ?: 0, if (more > 0) "$more more waiting" else null))
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notify(n: android.app.Notification) {
        if (canNotify(this)) runCatching { NotificationManagerCompat.from(this).notify(ONGOING_ID, n) }
    }

    companion object {
        private const val CHANNEL_ID = "downloads"
        private const val ONGOING_ID = 7301
        private const val ACTION_PAUSE_ALL = "com.ricky.kanbu.download.PAUSE_ALL"

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
        }

        /** "Downloaded: Frieren · Episode 5", tapping opens Kanbu. */
        fun notifyFinished(context: Context, task: DownloadTask) {
            if (!canNotify(context)) return
            ensureChannel(context)
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Downloaded")
                .setContentText("${task.animeTitle} · Episode ${task.episode}")
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify((ONGOING_ID + task.id).toInt(), n) }
        }

        private fun ongoing(context: Context, title: String, text: String?, done: Long, total: Long, sub: String?) =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setSubText(sub)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(openApp(context))
                .setProgress(if (total > 0) 1000 else 0, if (total > 0) (done * 1000 / total).toInt() else 0, total <= 0)
                .addAction(
                    0, "Pause all",
                    PendingIntent.getService(
                        context, 1, Intent(context, DownloadService::class.java).setAction(ACTION_PAUSE_ALL),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
                .build()

        private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW))
            }
        }

        private fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}
