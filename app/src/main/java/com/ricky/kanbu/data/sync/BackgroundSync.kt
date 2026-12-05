package com.ricky.kanbu.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ricky.kanbu.appContainer
import java.util.concurrent.TimeUnit

/**
 * Sync while the app is closed. Android runs this even after the app is swiped away or the phone
 * restarts, when there's a network connection and the battery isn't low.
 */
object BackgroundSync {
    private const val PERIODIC = "kanbu-periodic-sync"
    private const val CATCH_UP = "kanbu-catch-up-sync"
    const val INTERVAL_HOURS = 3L

    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    /** Every few hours: new-episode alerts, and (when signed in) the MAL list and notes/favourites from other devices. */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /**
     * Soon after a local change: makes sure it reaches MAL and the sync server even if the app is
     * closed right away or there's no signal yet (it waits for a connection).
     */
    fun scheduleCatchUp(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(30, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(CATCH_UP, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).apply {
            cancelUniqueWork(PERIODIC)
            cancelUniqueWork(CATCH_UP)
        }
    }
}

class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext.appContainer()
        val failures = mutableListOf<Throwable>()

        // 1. Sync first (when signed in), so the alerts below know your latest episode progress.
        if (app.auth.loggedIn.value) {
            app.library.sync().exceptionOrNull()?.let { failures += it }
            app.sync.syncNow().exceptionOrNull()?.let { failures += it }
        }

        // 2. New-episode notifications; works without a MAL sign-in too.
        runCatching { app.alerts.check(app.library.all()) }.exceptionOrNull()?.let { failures += it }

        // Retry later only for problems that can go away (network, server busy); not for sign-in problems.
        val retryable = failures.any { e ->
            when (e) {
                is SyncHttpException -> e.code == 0 || e.code == 429 || e.code >= 500
                else -> e.message?.contains("reach", ignoreCase = true) == true || e is java.io.IOException
            }
        }
        return if (retryable && runAttemptCount < 5) Result.retry() else Result.success()
    }
}
