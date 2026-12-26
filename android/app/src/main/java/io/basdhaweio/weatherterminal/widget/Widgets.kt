package io.basdhaweio.weatherterminal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import io.basdhaweio.weatherterminal.MainActivity
import io.basdhaweio.weatherterminal.R
import io.basdhaweio.weatherterminal.data.Format
import io.basdhaweio.weatherterminal.data.Prefs
import io.basdhaweio.weatherterminal.data.Snapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private const val ACTION_REFRESH = "io.basdhaweio.weatherterminal.widget.REFRESH"

/** Shared behaviour: draw from the cached snapshot, keep the background refresh alive. */
abstract class BaseWidget : AppWidgetProvider() {
    abstract fun render(ctx: Context, s: Snapshot?): RemoteViews

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val views = render(ctx, Snapshot.fromJson(Prefs.snapshotJson(ctx)))
        ids.forEach { mgr.updateAppWidget(it, views) }
        Refresh.ensurePeriodic(ctx)
        Refresh.ifStale(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_REFRESH) Refresh.tapped(ctx)
    }

    override fun onDisabled(ctx: Context) {
        if (!Widgets.anyPlaced(ctx)) Refresh.cancelPeriodic(ctx)
    }
}

class ConditionsWidget : BaseWidget() {
    override fun render(ctx: Context, s: Snapshot?) = Widgets.conditions(ctx, s)
}

class ForecastWidget : BaseWidget() {
    override fun render(ctx: Context, s: Snapshot?) = Widgets.forecast(ctx, s)
}

class BulletinWidget : BaseWidget() {
    override fun render(ctx: Context, s: Snapshot?) = Widgets.bulletin(ctx, s)
}

object Widgets {
    private val providers = listOf(
        ConditionsWidget::class.java, ForecastWidget::class.java, BulletinWidget::class.java)

    fun anyPlaced(ctx: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(ctx)
        return providers.any { mgr.getAppWidgetIds(ComponentName(ctx, it)).isNotEmpty() }
    }

    fun redrawAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val s = Snapshot.fromJson(Prefs.snapshotJson(ctx))
        providers.forEach { cls ->
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
            if (ids.isNotEmpty()) {
                val views = when (cls) {
                    ConditionsWidget::class.java -> conditions(ctx, s)
                    ForecastWidget::class.java -> forecast(ctx, s)
                    else -> bulletin(ctx, s)
                }
                ids.forEach { mgr.updateAppWidget(it, views) }
            }
        }
    }

    // ── shared pieces ──

    private fun openApp(ctx: Context, tab: String): PendingIntent = PendingIntent.getActivity(
        ctx, tab.hashCode(),
        Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, tab)
            .setAction("open-$tab")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun refreshIntent(ctx: Context, cls: Class<*>): PendingIntent = PendingIntent.getBroadcast(
        ctx, 0, Intent(ctx, cls).setAction(ACTION_REFRESH),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun clock(ms: Long, zone: String? = null): String =
        SimpleDateFormat("h:mm a", Locale.US).apply {
            if (zone != null) timeZone = TimeZone.getTimeZone(zone)
        }.format(Date(ms))

    /** The refresh button: "↻ 3:42 PM", "↻ Updating…" right after a tap, or a note when the data is old or a refresh failed. */
    private fun footer(ctx: Context, v: RemoteViews, s: Snapshot?, cls: Class<*>) {
        val now = System.currentTimeMillis()
        val text = when {
            // a tap shows at once; if nothing has come back after two minutes the label goes back to the time
            now - Prefs.refreshAskedAt(ctx) < 2 * 60_000L -> ctx.getString(R.string.widget_updating)
            s == null -> ctx.getString(R.string.widget_loading)
            now - Prefs.refreshFailedAt(ctx) < 15 * 60_000L -> "↻ ${clock(s.fetchedAt)} · ${ctx.getString(R.string.widget_failed)}"
            now - s.fetchedAt > 2 * 60 * 60 * 1000L -> "↻ ${clock(s.fetchedAt)} · ${ctx.getString(R.string.widget_stale)}"
            else -> "↻ ${clock(s.fetchedAt)}"
        }
        v.setTextViewText(R.id.w_updated, text)
        v.setOnClickPendingIntent(R.id.w_updated, refreshIntent(ctx, cls))
    }

    private fun today(s: Snapshot) = s.days.firstOrNull()

    /** Hours from [now] until a clock time such as "3:45 AM" next comes round in [zone], or null if it can't be read. */
    internal fun hoursUntil(clockText: String, zone: String, now: Long): Double? = try {
        val tz = TimeZone.getTimeZone(zone)
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(Date(now))
        val at = SimpleDateFormat("yyyy-MM-dd h:mm a", Locale.US).apply { timeZone = tz }.parse("$day $clockText")!!.time
        ((if (at < now - 30 * 60_000L) at + 86_400_000L else at) - now) / 3_600_000.0
    } catch (e: Exception) {
        null
    }

    // ── Current conditions (2×2) ──
    fun conditions(ctx: Context, s: Snapshot?): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_conditions)
        v.setOnClickPendingIntent(R.id.w_root, openApp(ctx, "local"))
        footer(ctx, v, s, ConditionsWidget::class.java)
        if (s == null) return v
        val f = Prefs.place(ctx).useFahrenheit
        v.setTextViewText(R.id.w_place, s.place.ifBlank { ctx.getString(R.string.app_name) })
        v.setTextViewText(R.id.w_temp, Format.temp(s.tempC, f))
        v.setTextViewText(R.id.w_icon, Format.icon(s.code, s.isDay))
        v.setTextViewText(R.id.w_cond, Format.describe(s.code))
        today(s)?.let {
            v.setTextViewText(R.id.w_hilo,
                "H ${Format.temp(it.hiC, f)}  L ${Format.temp(it.loC, f)}  💧${it.pop}%")
        }
        alertLine(v, s)
        return v
    }

    private fun alertLine(v: RemoteViews, s: Snapshot) {
        if (s.alert != null) {
            v.setTextViewText(R.id.w_alert,
                "⚠ ${s.alert}" + if (s.alertCount > 1) " +${s.alertCount - 1}" else "")
            v.setViewVisibility(R.id.w_alert, View.VISIBLE)
        } else {
            v.setViewVisibility(R.id.w_alert, View.GONE)
        }
    }

    // ── Now + five days (4×2) ──
    private val dayIds = arrayOf(
        intArrayOf(R.id.w_d1_dow, R.id.w_d1_icon, R.id.w_d1_hi, R.id.w_d1_lo),
        intArrayOf(R.id.w_d2_dow, R.id.w_d2_icon, R.id.w_d2_hi, R.id.w_d2_lo),
        intArrayOf(R.id.w_d3_dow, R.id.w_d3_icon, R.id.w_d3_hi, R.id.w_d3_lo),
        intArrayOf(R.id.w_d4_dow, R.id.w_d4_icon, R.id.w_d4_hi, R.id.w_d4_lo),
        intArrayOf(R.id.w_d5_dow, R.id.w_d5_icon, R.id.w_d5_hi, R.id.w_d5_lo),
    )

    fun forecast(ctx: Context, s: Snapshot?): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_forecast)
        v.setOnClickPendingIntent(R.id.w_root, openApp(ctx, "local"))
        footer(ctx, v, s, ForecastWidget::class.java)
        if (s == null) return v
        val f = Prefs.place(ctx).useFahrenheit
        v.setTextViewText(R.id.w_place, s.place.ifBlank { ctx.getString(R.string.app_name) })
        v.setTextViewText(R.id.w_temp, Format.temp(s.tempC, f))
        v.setTextViewText(R.id.w_icon, Format.icon(s.code, s.isDay))
        v.setTextViewText(R.id.w_cond,
            "${Format.describe(s.code)} · feels ${Format.temp(s.feelsC, f)}")
        days(v, s, f)
        alertLine(v, s)
        return v
    }

    /** The row of days (weekday, sky, high and low), shared by the forecast and the bulletin. */
    private fun days(v: RemoteViews, s: Snapshot, f: Boolean) {
        val dow = SimpleDateFormat("EEE", Locale.US).apply { timeZone = TimeZone.getTimeZone(s.timeZone) }
        dayIds.forEachIndexed { i, ids ->
            val d = s.days.getOrNull(i)
            if (d == null) {
                ids.forEach { v.setTextViewText(it, "") }
            } else {
                // Noon of that day, so the weekday is right in every time zone
                val label = if (i == 0) "TODAY" else dow.format(Date(d.epochSec * 1000 + 12 * 3600 * 1000L)).uppercase(Locale.US)
                v.setTextViewText(ids[0], label)
                v.setTextViewText(ids[1], Format.icon(d.code))
                v.setTextViewText(ids[2], Format.temp(d.hiC, f))
                v.setTextViewText(ids[3], Format.temp(d.loC, f))
            }
        }
    }

    // ── Bulletin (4×3): now, four gauges (wind, rain, space weather, moon), the next tide, the coming days ──
    fun bulletin(ctx: Context, s: Snapshot?): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_bulletin)
        v.setOnClickPendingIntent(R.id.w_root, openApp(ctx, "local"))
        v.setOnClickPendingIntent(R.id.w_row_space, openApp(ctx, "space"))
        v.setOnClickPendingIntent(R.id.w_row_sky, openApp(ctx, "sky"))
        footer(ctx, v, s, BulletinWidget::class.java)
        if (s == null) return v
        val place = Prefs.place(ctx)
        val f = place.useFahrenheit
        val t = today(s)
        v.setTextViewText(R.id.w_place, s.place.ifBlank { ctx.getString(R.string.app_name) })
        v.setTextViewText(R.id.w_temp, Format.temp(s.tempC, f))
        v.setTextViewText(R.id.w_icon, Format.icon(s.code, s.isDay))
        v.setTextViewText(R.id.w_cond, "${Format.describe(s.code)} · feels ${Format.temp(s.feelsC, f)}")

        val density = ctx.resources.displayMetrics.density
        val px = (48 * density).toInt()   // small on purpose: a widget update has to fit through one binder call

        // Wind: a compass arrow along it
        v.setImageViewBitmap(R.id.w_wind_img, Icons.wind(px, s.windDir))
        v.setTextViewText(R.id.w_wind, "${Format.compass(s.windDir)} ${s.windKt.roundToInt()} kt")

        // Rain: a drop filled to today's chance
        val pop = t?.pop
        v.setImageViewBitmap(R.id.w_rain_img, Icons.rain(px, pop))
        v.setTextViewText(R.id.w_rain, if (pop != null) "$pop%" else "—")

        // Aurora: grows with the planetary K index (0 to 9)
        val kp = s.kp
        v.setImageViewBitmap(R.id.w_space_img, Icons.aurora(px, kp))
        v.setTextViewText(R.id.w_space, if (kp != null) "Kp ${String.format(Locale.US, "%.1f", kp)}" else "—")

        // Moon: the disc as it is lit tonight, the right way round for this hemisphere
        val moon = Format.moonParts(System.currentTimeMillis())
        v.setImageViewBitmap(R.id.w_moon_img, Icons.moon(px, moon.illum / 100.0, moon.waxing, s.lat < 0))
        v.setTextViewText(R.id.w_moon, "${moon.illum}%")

        // Tide: "Low 3:45 AM · -0.9 ft" becomes the curve up to that low, with a dot for now
        val tide = s.tide
        val kind = tide?.substringBefore(' ')
        val known = tide != null && (kind == "High" || kind == "Low")
        val clock = if (known) tide!!.substringAfter(' ').substringBefore(" · ") else null
        v.setImageViewBitmap(R.id.w_tide_img, Icons.tide((256 * density).toInt(), (27 * density).toInt(),
            if (known) kind == "High" else null, clock?.let { hoursUntil(it, s.timeZone, System.currentTimeMillis()) }))
        v.setTextViewText(R.id.w_tide, when {
            known -> "$kind tide ${tide!!.substringAfter(' ')}"
            tide != null -> tide
            else -> ctx.getString(if (place.tideStation == null) R.string.widget_no_tide else R.string.widget_tide_pending)
        })

        days(v, s, f)
        alertLine(v, s)
        return v
    }
}
