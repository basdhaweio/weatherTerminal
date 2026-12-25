package io.basdhaweio.weatherterminal

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import io.basdhaweio.weatherterminal.data.Format
import io.basdhaweio.weatherterminal.data.Place
import io.basdhaweio.weatherterminal.data.Prefs
import io.basdhaweio.weatherterminal.data.Snapshot
import io.basdhaweio.weatherterminal.data.WeatherRepo
import io.basdhaweio.weatherterminal.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val place = Place(27.7676, -82.6403, "St. Petersburg, FL", true, "8726520", "St. Petersburg")

    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    /** Serves the captured responses instead of the network. */
    private val canned: (String) -> String = { url ->
        when {
            "open-meteo" in url -> res("open_meteo.json")
            "weather.gov" in url -> res("nws_alerts.json")
            "swpc" in url -> res("swpc_kp.json")
            "tidesandcurrents" in url -> res("coops_hilo.json")
            else -> error("unexpected url $url")
        }
    }

    @Test fun parsesWeather() {
        val s = WeatherRepo.parseWeather(res("open_meteo.json"), place)
        assertEquals(22.4, s.tempC, 0.001)
        assertEquals("America/New_York", s.timeZone)
        assertEquals(6, s.days.size)
        assertEquals(70, s.days[1].pop)
        assertTrue("a null forecast value must not crash", s.days[5].hiC.isNaN())
    }

    @Test fun parsesLiveNoaaAndNwsPayloads() {
        // Captured from the real services on 2026-12-24
        assertEquals(4.67, WeatherRepo.parseKp(res("swpc_kp.json"))!!, 0.001)
        val alerts = WeatherRepo.parseAlerts(res("nws_alerts.json"))!!
        assertEquals("Rip Current Statement", alerts.first)
        // At 2026-12-24 06:00 UTC the next extreme in the capture is the 08:45 low
        val tide = WeatherRepo.parseTide(res("coops_hilo.json"), "America/New_York", true, 1798092000000L)
        assertEquals("Low 3:45 AM · -0.9 ft", tide)
    }

    @Test fun kpParserAcceptsOlderArrayFormat() {
        assertEquals(2.33, WeatherRepo.parseKp("""[["time_tag","Kp"],["2026-05-22 09:00:00","2.33"]]""")!!, 0.001)
    }

    @Test fun fetchSurvivesOptionalFeedFailures() {
        val s = WeatherRepo.fetch(place) { url -> if ("open-meteo" in url) res("open_meteo.json") else throw java.io.IOException("down") }
        assertNull(s.alert); assertNull(s.kp); assertNull(s.tide)
        assertEquals(22.4, s.tempC, 0.001)
    }

    @Test fun snapshotRoundTrips() {
        val s = WeatherRepo.fetch(place, canned)
        // The fixture's last day has null values; they must survive storage (JSON cannot hold NaN)
        assertEquals(s.toJson(), Snapshot.fromJson(s.toJson())!!.toJson())
        assertTrue(Snapshot.fromJson(s.toJson())!!.days[5].hiC.isNaN())
        assertEquals(s.days[1], Snapshot.fromJson(s.toJson())!!.days[1])
        assertNull(Snapshot.fromJson("not json"))
    }

    @Test fun formatting() {
        assertEquals("72°", Format.temp(22.4, true))
        assertEquals("22°", Format.temp(22.4, false))
        assertEquals("--", Format.temp(Double.NaN, true))
        assertEquals("NE", Format.compass(55)); assertEquals("N", Format.compass(359)); assertEquals("N", Format.compass(-2))
        assertTrue(Format.moon(1798128000000L).contains("Full moon"))
        // 06:00 UTC is 1:00 AM in New York: a 3:45 AM tide is 2.75 hours off, and a 12:15 AM one comes round tomorrow
        assertEquals(2.75, Widgets.hoursUntil("3:45 AM", "America/New_York", 1798092000000L)!!, 0.01)
        assertEquals(23.25, Widgets.hoursUntil("12:15 AM", "America/New_York", 1798092000000L)!!, 0.01)
        assertTrue("waxing two days after a new moon", Format.moonParts(947182440000L + 2 * 86400000L).waxing)
        assertFalse("waning a week after full", Format.moonParts(947182440000L + 22 * 86400000L).waxing)   // 2026-12-24 is full (99% lit)
    }

    private fun text(root: View, id: Int) = root.findViewById<TextView>(id).text.toString()

    @Test fun widgetsInflateAndFillWithData() {
        Prefs.savePlace(ctx, place)
        val s = WeatherRepo.fetch(place, canned)
        val parent = FrameLayout(ctx)

        val c = Widgets.conditions(ctx, s).apply(ctx, parent)
        assertEquals("72°", text(c, R.id.w_temp))
        assertEquals("St. Petersburg, FL", text(c, R.id.w_place))
        assertEquals("Partly cloudy", text(c, R.id.w_cond))
        assertTrue(text(c, R.id.w_hilo).startsWith("H 75°  L 58°"))
        assertEquals(View.VISIBLE, c.findViewById<View>(R.id.w_alert).visibility)
        assertTrue(text(c, R.id.w_alert).contains("Rip Current Statement"))

        val f = Widgets.forecast(ctx, s).apply(ctx, parent)
        assertEquals("TODAY", text(f, R.id.w_d1_dow))
        assertEquals("FRI", text(f, R.id.w_d2_dow))       // 2026-12-25 in the location's zone
        assertEquals("75°", text(f, R.id.w_d2_hi))
        assertEquals("71°", text(f, R.id.w_d5_hi))

        val b = Widgets.bulletin(ctx, s).apply(ctx, parent)
        assertEquals("NE 9 kt", text(b, R.id.w_wind))
        assertEquals("Wind", text(b, R.id.w_gust))
        assertEquals("Kp 4.7", text(b, R.id.w_space))
        assertEquals("Aurora", text(b, R.id.w_space_sub))
        assertEquals("20%", text(b, R.id.w_rain))
        assertEquals("FRI", text(b, R.id.w_d2_dow))
        assertNotNull((b.findViewById<android.widget.ImageView>(R.id.w_moon_img)).drawable)
        assertNotNull(text(b, R.id.w_tide))
        assertFalse(text(b, R.id.w_updated).isBlank())
    }

    @Test fun widgetsInflateBeforeAnyData() {
        val parent = FrameLayout(ctx)
        listOf(Widgets.conditions(ctx, null), Widgets.forecast(ctx, null), Widgets.bulletin(ctx, null)).forEach {
            val v = it.apply(ctx, parent)
            assertEquals(ctx.getString(R.string.widget_loading), text(v, R.id.w_updated))
        }
    }

    @Test fun metricUnitsFollowTheDashboard() {
        Prefs.savePlace(ctx, place.copy(useFahrenheit = false))
        val v = Widgets.conditions(ctx, WeatherRepo.fetch(place, canned)).apply(ctx, FrameLayout(ctx))
        assertEquals("22°", text(v, R.id.w_temp))
    }
}
