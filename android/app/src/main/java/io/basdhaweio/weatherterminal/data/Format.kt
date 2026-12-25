package io.basdhaweio.weatherterminal.data

import kotlin.math.cos
import kotlin.math.roundToInt

/** Small presentation helpers shared by the widgets (mirrors the dashboard's wording). */
object Format {
    fun temp(c: Double, fahrenheit: Boolean): String =
        if (c.isNaN()) "--" else "${(if (fahrenheit) c * 9 / 5 + 32 else c).roundToInt()}°"

    private val dirs = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

    fun compass(deg: Int): String = dirs[(((deg % 360) + 360) % 360 / 22.5).roundToInt() % 16]

    fun icon(code: Int, isDay: Boolean = true): String = when (code) {
        0 -> if (isDay) "☀️" else "🌙"
        1 -> if (isDay) "🌤️" else "🌙"
        2 -> "⛅"
        3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 80 -> "🌦️"
        55, 56, 57, 61, 63, 65, 66, 67, 81 -> "🌧️"
        71, 73, 77, 85 -> "🌨️"
        75, 86 -> "❄️"
        82, 95, 96, 99 -> "⛈️"
        else -> "🌡️"
    }

    fun describe(code: Int): String = when (code) {
        0 -> "Clear"; 1 -> "Mainly clear"; 2 -> "Partly cloudy"; 3 -> "Overcast"
        45 -> "Fog"; 48 -> "Freezing fog"
        51 -> "Light drizzle"; 53 -> "Drizzle"; 55 -> "Heavy drizzle"; 56, 57 -> "Freezing drizzle"
        61 -> "Light rain"; 63 -> "Rain"; 65 -> "Heavy rain"; 66, 67 -> "Freezing rain"
        71 -> "Light snow"; 73 -> "Snow"; 75 -> "Heavy snow"; 77 -> "Snow grains"
        80 -> "Showers"; 81 -> "Heavy showers"; 82 -> "Violent showers"
        85 -> "Snow showers"; 86 -> "Heavy snow showers"
        95 -> "Thunderstorm"; 96, 99 -> "Thunderstorm, hail"
        else -> "—"
    }

    fun kpLabel(kp: Double): String = when {
        kp >= 8 -> "severe storm"; kp >= 7 -> "strong storm"; kp >= 6 -> "moderate storm"
        kp >= 5 -> "minor storm"; kp >= 4 -> "active"; kp >= 3 -> "unsettled"; else -> "quiet"
    }

    class Moon(val icon: String, val name: String, val illum: Int, val waxing: Boolean)

    /** Moon phase from the mean synodic month — within a few hours, plenty for a glanceable label. */
    fun moonParts(nowMs: Long): Moon {
        val synodic = 29.530588853
        val knownNew = 947182440000L // 2000-01-06 18:14 UTC
        val age = (((nowMs - knownNew) / 86400000.0) % synodic + synodic) % synodic
        val illum = (50 * (1 - cos(2 * Math.PI * age / synodic))).roundToInt()
        val idx = ((age / synodic) * 8).roundToInt() % 8
        val names = arrayOf("New moon", "Waxing crescent", "First quarter", "Waxing gibbous",
            "Full moon", "Waning gibbous", "Last quarter", "Waning crescent")
        val icons = arrayOf("🌑", "🌒", "🌓", "🌔", "🌕", "🌖", "🌗", "🌘")
        return Moon(icons[idx], names[idx], illum, age < synodic / 2)
    }

    fun moon(nowMs: Long): String = moonParts(nowMs).let { "${it.icon} ${it.name} · ${it.illum}%" }
}
