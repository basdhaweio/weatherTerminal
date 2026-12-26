package io.basdhaweio.weatherterminal.data

import android.content.Context

/** Location and units chosen in the dashboard, mirrored here so widgets can use them. */
data class Place(
    val lat: Double,
    val lng: Double,
    val name: String,
    val useFahrenheit: Boolean,
    val tideStation: String?,
    val tideStationName: String?,
)

object Prefs {
    private const val FILE = "weather_terminal"
    private const val K_LAT = "lat"
    private const val K_LNG = "lng"
    private const val K_NAME = "name"
    private const val K_F = "fahrenheit"
    private const val K_TIDE = "tide_station"
    private const val K_TIDE_NAME = "tide_station_name"
    private const val K_SNAPSHOT = "snapshot"

    // Same default as the dashboard until the user picks a location there
    private const val DEFAULT_LAT = 27.7676
    private const val DEFAULT_LNG = -82.6403
    private const val DEFAULT_NAME = "St. Petersburg, FL"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun place(ctx: Context): Place {
        val p = sp(ctx)
        return Place(
            lat = java.lang.Double.longBitsToDouble(
                p.getLong(K_LAT, java.lang.Double.doubleToLongBits(DEFAULT_LAT))),
            lng = java.lang.Double.longBitsToDouble(
                p.getLong(K_LNG, java.lang.Double.doubleToLongBits(DEFAULT_LNG))),
            name = p.getString(K_NAME, DEFAULT_NAME) ?: DEFAULT_NAME,
            useFahrenheit = p.getBoolean(K_F, true),
            tideStation = p.getString(K_TIDE, null),
            tideStationName = p.getString(K_TIDE_NAME, null),
        )
    }

    /** @return true when anything a widget shows has changed. */
    fun savePlace(ctx: Context, new: Place): Boolean {
        val old = place(ctx)
        if (old == new) return false
        sp(ctx).edit()
            .putLong(K_LAT, java.lang.Double.doubleToLongBits(new.lat))
            .putLong(K_LNG, java.lang.Double.doubleToLongBits(new.lng))
            .putString(K_NAME, new.name)
            .putBoolean(K_F, new.useFahrenheit)
            .putString(K_TIDE, new.tideStation)
            .putString(K_TIDE_NAME, new.tideStationName)
            .apply()
        return true
    }

    fun snapshotJson(ctx: Context): String? = sp(ctx).getString(K_SNAPSHOT, null)

    fun saveSnapshotJson(ctx: Context, json: String) {
        sp(ctx).edit().putString(K_SNAPSHOT, json).apply()
    }

    // The refresh button: when it was last tapped (so the widget can say "Updating…" at once), and when a
    // refresh last failed (so it can say why the time on it is old). Both are cleared by a refresh that works.
    fun refreshAskedAt(ctx: Context): Long = sp(ctx).getLong("refresh_asked", 0L)
    fun refreshFailedAt(ctx: Context): Long = sp(ctx).getLong("refresh_failed", 0L)
    fun markRefreshAsked(ctx: Context) { sp(ctx).edit().putLong("refresh_asked", System.currentTimeMillis()).commit() }
    fun markRefreshDone(ctx: Context, ok: Boolean) {
        sp(ctx).edit().putLong("refresh_asked", 0L).putLong("refresh_failed", if (ok) 0L else System.currentTimeMillis()).commit()
    }
}
