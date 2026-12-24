package io.basdhaweio.weatherterminal.data

import org.json.JSONArray
import org.json.JSONObject

data class DayForecast(val epochSec: Long, val code: Int, val hiC: Double, val loC: Double, val pop: Int)

/** Everything the widgets draw, captured at one moment. Temperatures are stored in °C. */
data class Snapshot(
    val fetchedAt: Long,
    val lat: Double,
    val lng: Double,
    val place: String,
    val timeZone: String,
    val tempC: Double,
    val feelsC: Double,
    val code: Int,
    val isDay: Boolean,
    val humidity: Int,
    val windKt: Double,
    val windDir: Int,
    val gustKt: Double,
    val pressureHpa: Double,
    val days: List<DayForecast>,
    val alert: String?,
    val alertCount: Int,
    val kp: Double?,
    val tide: String?,
) {
    // JSON has no NaN; a missing forecast value is stored as null
    private fun num(v: Double): Any = if (v.isNaN() || v.isInfinite()) JSONObject.NULL else v

    fun toJson(): String = JSONObject().apply {
        put("fetchedAt", fetchedAt); put("lat", lat); put("lng", lng)
        put("place", place); put("timeZone", timeZone)
        put("tempC", num(tempC)); put("feelsC", num(feelsC)); put("code", code); put("isDay", isDay)
        put("humidity", humidity); put("windKt", num(windKt)); put("windDir", windDir)
        put("gustKt", num(gustKt)); put("pressureHpa", num(pressureHpa))
        put("days", JSONArray().also { arr ->
            days.forEach { d ->
                arr.put(JSONObject().apply {
                    put("t", d.epochSec); put("code", d.code)
                    put("hi", num(d.hiC)); put("lo", num(d.loC)); put("pop", d.pop)
                })
            }
        })
        putOpt("alert", alert); put("alertCount", alertCount)
        if (kp != null) put("kp", kp)
        putOpt("tide", tide)
    }.toString()

    companion object {
        fun fromJson(json: String?): Snapshot? = try {
            if (json == null) null else JSONObject(json).let { o ->
                val arr = o.getJSONArray("days")
                Snapshot(
                    fetchedAt = o.getLong("fetchedAt"),
                    lat = o.getDouble("lat"), lng = o.getDouble("lng"),
                    place = o.getString("place"), timeZone = o.getString("timeZone"),
                    tempC = o.optDouble("tempC", Double.NaN), feelsC = o.optDouble("feelsC", Double.NaN),
                    code = o.getInt("code"), isDay = o.getBoolean("isDay"),
                    humidity = o.getInt("humidity"), windKt = o.optDouble("windKt", 0.0),
                    windDir = o.getInt("windDir"), gustKt = o.optDouble("gustKt", 0.0),
                    pressureHpa = o.optDouble("pressureHpa", Double.NaN),
                    days = (0 until arr.length()).map { i ->
                        arr.getJSONObject(i).let { d ->
                            DayForecast(d.getLong("t"), d.getInt("code"),
                                d.optDouble("hi", Double.NaN), d.optDouble("lo", Double.NaN), d.getInt("pop"))
                        }
                    },
                    alert = if (o.isNull("alert")) null else o.getString("alert"),
                    alertCount = o.optInt("alertCount", 0),
                    kp = if (o.has("kp")) o.getDouble("kp") else null,
                    tide = if (o.isNull("tide")) null else o.getString("tide"),
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
