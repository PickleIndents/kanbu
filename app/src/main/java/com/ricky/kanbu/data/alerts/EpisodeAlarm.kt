package com.ricky.kanbu.data.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * An alarm at an episode's airing time that posts its notification. Exact when Android allows exact alarms
 * (Settings > Apps > Kanbu > Alarms & reminders); otherwise Android may hold it a few minutes to save battery.
 */
object EpisodeAlarm {
    private const val ACTION = "com.ricky.kanbu.EPISODE_AIRED"
    private const val EXTRA_ID = "anime_id"
    private const val EXTRA_TITLE = "title"
    private const val EXTRA_EPISODE = "episode"
    private const val EXTRA_AT = "aired_at"

    fun schedule(context: Context, ep: AiredEpisode) {
        if (EpisodeAlerts.alreadyNotified(context, ep)) return
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, EpisodeAlarmReceiver::class.java).setAction(ACTION)
            .putExtra(EXTRA_ID, ep.animeId).putExtra(EXTRA_TITLE, ep.title)
            .putExtra(EXTRA_EPISODE, ep.episode).putExtra(EXTRA_AT, ep.airedAt)
        // One alarm per show: scheduling again (next check) replaces it rather than adding another.
        val pending = PendingIntent.getBroadcast(context, ep.animeId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val at = ep.airedAt * 1000
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        runCatching {
            if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    internal fun episodeOf(intent: Intent): AiredEpisode? {
        if (intent.action != ACTION) return null
        val id = intent.getIntExtra(EXTRA_ID, 0).takeIf { it > 0 } ?: return null
        return AiredEpisode(id, intent.getStringExtra(EXTRA_TITLE).orEmpty(), intent.getIntExtra(EXTRA_EPISODE, 0), intent.getLongExtra(EXTRA_AT, 0))
    }
}

class EpisodeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ep = EpisodeAlarm.episodeOf(intent) ?: return
        if (EpisodeAlerts.isEnabled(context)) EpisodeAlerts.post(context, ep)
    }
}
