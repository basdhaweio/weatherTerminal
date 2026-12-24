package io.basdhaweio.weatherterminal.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import io.basdhaweio.weatherterminal.data.Prefs
import io.basdhaweio.weatherterminal.data.Snapshot
import io.basdhaweio.weatherterminal.data.WeatherRepo
import java.util.concurrent.TimeUnit

/** Background fetch for the widgets: every 30 minutes while any widget exists, plus on demand. */
class RefreshWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result = try {
        val snapshot = WeatherRepo.fetch(Prefs.place(applicationContext))
        Prefs.saveSnapshotJson(applicationContext, snapshot.toJson())
        Widgets.redrawAll(applicationContext)
        Result.success()
    } catch (_: Exception) {
        // Keep showing the last good data; the widget marks it as stale by its timestamp
        Widgets.redrawAll(applicationContext)
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}

object Refresh {
    private const val PERIODIC = "widget-refresh"
    private const val ONCE = "widget-refresh-now"
    const val STALE_MS = 20 * 60 * 1000L

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun ensurePeriodic(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES).setConstraints(online).build())
    }

    fun cancelPeriodic(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
    }

    fun now(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            ONCE, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(online).build())
    }

    fun ifStale(ctx: Context) {
        val s = Snapshot.fromJson(Prefs.snapshotJson(ctx))
        val p = Prefs.place(ctx)
        val wrongPlace = s != null && (s.lat != p.lat || s.lng != p.lng)
        if (s == null || wrongPlace || System.currentTimeMillis() - s.fetchedAt > STALE_MS) now(ctx)
    }
}
