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

/** Android runs this even after the app is swiped away or the phone restarts, when online and the battery isn't low. */
object BackgroundSync {
    private const val PERIODIC = "kanbu-periodic-sync"
    private const val CATCH_UP = "kanbu-catch-up-sync"
    const val INTERVAL_HOURS = 3L

    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    /** Every few hours: episode alerts, plus the MAL list and notes/favourites when signed in. */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Waits for a connection, so a change still goes out if the app is closed right away. */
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

        // Sync first so the alerts below know the latest episode progress.
        if (app.auth.loggedIn.value) {
            app.library.sync().exceptionOrNull()?.let { failures += it }
            app.sync.syncNow().exceptionOrNull()?.let { failures += it }
        }

        // Works without a MAL sign-in too.
        runCatching { app.alerts.check(app.library.all()) }.exceptionOrNull()?.let { failures += it }
        // Alarms at the airing times of the next few hours' episodes, so alerts come on time.
        runCatching { app.alerts.scheduleUpcoming(app.library.all()) }.exceptionOrNull()?.let { failures += it }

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
