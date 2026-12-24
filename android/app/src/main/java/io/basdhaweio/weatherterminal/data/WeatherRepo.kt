package io.basdhaweio.weatherterminal.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Fetches the handful of values the widgets show. Same free, keyless sources as the
 * dashboard: Open-Meteo (weather), NWS (alerts), NOAA SWPC (Kp) and NOAA CO-OPS (tides).
 */
object WeatherRepo {
    private const val UA = "WeatherTerminal-Android (github.com/basdhaweio/weatherTerminal)"

    fun httpGet(url: String, timeoutMs: Int = 15000): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "application/json, application/geo+json, */*")
            val code = c.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code from ${c.url.host}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Weather is required; alerts, Kp and tides are best-effort and simply absent on failure. */
    fun fetch(place: Place, get: (String) -> String = { httpGet(it) }): Snapshot {
        val weather = parseWeather(get(weatherUrl(place)), place)
        val alerts = runCatching { parseAlerts(get(
            "https://api.weather.gov/alerts/active?point=${place.lat},${place.lng}")) }.getOrNull()
        val kp = runCatching { parseKp(get(
            "https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json")) }.getOrNull()
        val tide = place.tideStation?.let { st ->
            runCatching { parseTide(get(tideUrl(st, place.useFahrenheit)), weather.timeZone,
                place.useFahrenheit, System.currentTimeMillis()) }.getOrNull()
        }
        return weather.copy(
            alert = alerts?.first, alertCount = alerts?.second ?: 0, kp = kp, tide = tide)
    }

    fun weatherUrl(p: Place) = "https://api.open-meteo.com/v1/forecast" +
        "?latitude=${p.lat}&longitude=${p.lng}&timezone=auto&timeformat=unixtime" +
        "&wind_speed_unit=kn&forecast_days=6" +
        "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code," +
        "pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,is_day" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"

    fun tideUrl(station: String, english: Boolean): String {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return "https://api.tidesandcurrents.noaa.gov/api/prod/datagetter" +
            "?begin_date=${fmt.format(Date())}&range=48&station=$station&product=predictions" +
            "&datum=MLLW&time_zone=gmt&units=${if (english) "english" else "metric"}" +
            "&interval=hilo&application=environmental_bulletin&format=json"
    }

    fun parseWeather(json: String, place: Place): Snapshot {
        val o = JSONObject(json)
        val c = o.getJSONObject("current")
        val d = o.getJSONObject("daily")
        val t = d.getJSONArray("time")
        val days = (0 until t.length()).map { i ->
            DayForecast(
                epochSec = t.getLong(i),
                code = d.getJSONArray("weather_code").optInt(i, 0),
                hiC = d.getJSONArray("temperature_2m_max").optDouble(i, Double.NaN),
                loC = d.getJSONArray("temperature_2m_min").optDouble(i, Double.NaN),
                pop = d.getJSONArray("precipitation_probability_max").optInt(i, 0),
            )
        }
        return Snapshot(
            fetchedAt = System.currentTimeMillis(),
            lat = place.lat, lng = place.lng, place = place.name,
            timeZone = o.optString("timezone", TimeZone.getDefault().id),
            tempC = c.getDouble("temperature_2m"),
            feelsC = c.optDouble("apparent_temperature", c.getDouble("temperature_2m")),
            code = c.optInt("weather_code", 0),
            isDay = c.optInt("is_day", 1) == 1,
            humidity = c.optInt("relative_humidity_2m", 0),
            windKt = c.optDouble("wind_speed_10m", 0.0),
            windDir = c.optInt("wind_direction_10m", 0),
            gustKt = c.optDouble("wind_gusts_10m", 0.0),
            pressureHpa = c.optDouble("pressure_msl", Double.NaN),
            days = days, alert = null, alertCount = 0, kp = null, tide = null,
        )
    }

    private val severityRank = mapOf("Extreme" to 4, "Severe" to 3, "Moderate" to 2, "Minor" to 1)

    /** @return the most severe active alert's name and the total count, or null when none. */
    fun parseAlerts(json: String): Pair<String, Int>? {
        val f = JSONObject(json).optJSONArray("features") ?: return null
        if (f.length() == 0) return null
        val props = (0 until f.length()).map { f.getJSONObject(it).getJSONObject("properties") }
        val top = props.maxByOrNull { severityRank[it.optString("severity")] ?: 0 } ?: return null
        return top.optString("event", "Weather alert") to props.size
    }

    fun parseKp(json: String): Double? {
        val a = JSONArray(json)
        for (i in a.length() - 1 downTo 0) {
            // NOAA has served both an array of objects and an array of arrays with a header row
            val v = when (val row = a.get(i)) {
                is JSONObject -> row.optDouble("Kp", Double.NaN)
                is JSONArray -> row.optString(1).toDoubleOrNull() ?: Double.NaN
                else -> Double.NaN
            }
            if (!v.isNaN()) return v
        }
        return null
    }

    /** Next high or low after [nowMs], e.g. "High 1:08 AM · 2.6 ft". */
    fun parseTide(json: String, zone: String, english: Boolean, nowMs: Long): String? {
        val p = JSONObject(json).optJSONArray("predictions") ?: return null
        val inFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val outFmt = SimpleDateFormat("h:mm a", Locale.US).apply { timeZone = TimeZone.getTimeZone(zone) }
        for (i in 0 until p.length()) {
            val row = p.getJSONObject(i)
            val at = inFmt.parse(row.getString("t")) ?: continue
            if (at.time < nowMs) continue
            val height = row.getString("v").toDoubleOrNull() ?: continue
            val kind = if (row.optString("type") == "H") "High" else "Low"
            return "$kind ${outFmt.format(at)} · ${String.format(Locale.US, "%.1f", height)} ${if (english) "ft" else "m"}"
        }
        return null
    }
}
