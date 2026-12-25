package io.basdhaweio.weatherterminal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import io.basdhaweio.weatherterminal.data.Place
import io.basdhaweio.weatherterminal.data.Prefs
import io.basdhaweio.weatherterminal.data.WeatherRepo
import io.basdhaweio.weatherterminal.widget.Widgets
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws each widget to a PNG (build/widget-previews) so the layouts can be eyeballed without a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetRenderTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    private fun draw(name: String, rv: RemoteViews, wDp: Int, hDp: Int) {
        val d = ctx.resources.displayMetrics.density
        val w = (wDp * d).toInt(); val h = (hDp * d).toInt()
        val parent = FrameLayout(ctx)
        val v = rv.apply(ctx, parent)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply { drawColor(Color.rgb(40, 52, 70)) }.also { v.draw(it) }
        val out = File("build/widget-previews").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(out, "$name.png").length() > 1000)
    }

    @Test fun renderPreviews() {
        val place = Place(27.7676, -82.6403, "St. Petersburg, FL", true, "8726520", "St. Petersburg")
        Prefs.savePlace(ctx, place)
        val s = WeatherRepo.fetch(place) { url ->
            when {
                "open-meteo" in url -> res("open_meteo.json")
                "weather.gov" in url -> res("nws_alerts.json")
                "swpc" in url -> res("swpc_kp.json")
                else -> res("coops_hilo.json")
            }
        }
        draw("conditions", Widgets.conditions(ctx, s), 170, 170)
        draw("forecast", Widgets.forecast(ctx, s), 350, 170)
        draw("bulletin", Widgets.bulletin(ctx, s), 350, 250)
        draw("bulletin-noalert", Widgets.bulletin(ctx, s.copy(alert = null, tide = "Low 3:45 AM · -0.9 ft")), 350, 230)
        draw("bulletin-storm", Widgets.bulletin(ctx, s.copy(alert = null, kp = 7.3, windDir = 250, windKt = 24.0, tide = "High 9:12 PM · 2.4 ft")), 350, 230)
        draw("conditions-small", Widgets.conditions(ctx, s.copy(alert = null)), 130, 130)
        draw("forecast-empty", Widgets.forecast(ctx, null), 350, 170)
    }
}
