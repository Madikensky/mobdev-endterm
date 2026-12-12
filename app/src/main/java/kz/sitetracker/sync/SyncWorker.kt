package kz.sitetracker.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kz.sitetracker.SiteTrackerApplication
import kz.sitetracker.data.isTransient
import retrofit2.HttpException
import java.util.concurrent.TimeUnit

/**
 * Background sync: sends offline reports, refreshes data and raises notifications for what changed.
 * Runs only with a network connection. A passing network or server problem is retried with exponential backoff;
 * after [MAX_ATTEMPTS] tries this run gives up and the next scheduled run starts fresh.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as SiteTrackerApplication).container
        return try {
            container.syncCoordinator.run()?.let(container.notifier::show)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            when {
                // The session was ended by the interceptor; there is nothing left to sync for this user.
                (e as? HttpException)?.code() == 401 -> Result.success()
                e.isTransient() && runAttemptCount < MAX_ATTEMPTS -> Result.retry()
                else -> Result.failure()
            }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 4
    }
}

object SyncScheduler {
    private const val PERIODIC = "site-sync-periodic"
    private const val ONE_SHOT = "site-sync-now"

    private val needsNetwork = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Hourly sync while signed in: needs a connection and is skipped when the battery is low. */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancelPeriodic(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
    }

    /**
     * Runs one sync as soon as there is a connection. Used right after a report is queued offline: WorkManager
     * waits for the network by itself, so the report goes out the moment the phone is back online.
     */
    fun syncSoon(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(needsNetwork)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(ONE_SHOT, ExistingWorkPolicy.REPLACE, request)
    }
}
