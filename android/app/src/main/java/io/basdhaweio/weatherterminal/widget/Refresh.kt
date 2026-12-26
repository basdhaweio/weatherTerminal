package io.basdhaweio.weatherterminal.widget

import android.content.Context
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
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
        Prefs.markRefreshDone(applicationContext, true)
        Widgets.redrawAll(applicationContext)
        Result.success()
    } catch (_: Exception) {
        // Keep showing the last good data; the button says the refresh failed and how old the data is
        Prefs.markRefreshDone(applicationContext, false)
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

    /**
     * The refresh button was tapped: say so on the widgets at once, then fetch without waiting in Android's queue.
     * Expedited work starts straight away on Android 12 and later (older versions would need a notification for
     * it, so there it is ordinary work, which a tap usually gets promptly anyway).
     */
    fun tapped(ctx: Context) {
        Prefs.markRefreshAsked(ctx)
        Widgets.redrawAll(ctx)
        val request = OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(online)
        if (Build.VERSION.SDK_INT >= 31) request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        WorkManager.getInstance(ctx).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, request.build())
    }

    fun ifStale(ctx: Context) {
        val s = Snapshot.fromJson(Prefs.snapshotJson(ctx))
        val p = Prefs.place(ctx)
        val wrongPlace = s != null && (s.lat != p.lat || s.lng != p.lng)
        if (s == null || wrongPlace || System.currentTimeMillis() - s.fetchedAt > STALE_MS) now(ctx)
    }
}
