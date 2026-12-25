package io.basdhaweio.weatherterminal.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * The bulletin's pictures, drawn for the reading they stand for rather than picked from a fixed set: the moon lit
 * as it is tonight, an aurora that grows with Kp, a compass arrow along the wind, a drop filled to the chance of
 * rain, a wave with the way the tide is heading. Each is a small square bitmap handed to an ImageView.
 */
object Icons {
    private val SKY = Color.rgb(79, 195, 247)
    private val GOLD = Color.rgb(200, 151, 74)
    private val MUTED = Color.rgb(138, 155, 176)
    private val BRIGHT = Color.WHITE

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = Paint.Style.STROKE; strokeWidth = width
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private fun alpha(color: Int, a: Float) = Color.argb((255 * a.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color))
    private fun square(px: Int) = Bitmap.createBitmap(px.coerceAtLeast(8), px.coerceAtLeast(8), Bitmap.Config.ARGB_8888)

    /**
     * The moon's disc. [lit] is the lit fraction, 0 to 1. A waxing moon is lit on the right as seen from the
     * northern hemisphere and on the left from the southern; a waning one the other way round.
     */
    fun moon(px: Int, lit: Double, waxing: Boolean, southern: Boolean): Bitmap {
        val b = square(px); val c = Canvas(b); val s = b.width.toFloat()
        val cx = s / 2; val cy = s / 2; val r = s * 0.42f
        val dark = fill(Color.rgb(38, 46, 60))
        val light = fill(Color.rgb(244, 232, 190))
        c.drawCircle(cx, cy, r, dark)
        val k = lit.coerceIn(0.0, 1.0)
        if (k > 0.02) {
            val disc = RectF(cx - r, cy - r, cx + r, cy + r)
            val right = waxing != southern
            c.drawArc(disc, if (right) -90f else 90f, 180f, true, light)
            // The terminator is half an ellipse: it eats into the lit half before the quarter, and adds to it after.
            val rx = (r * abs(1 - 2 * k)).toFloat()
            if (rx > 0.5f) c.drawOval(RectF(cx - rx, cy - r, cx + rx, cy + r), if (k < 0.5) dark else light)
            // two faint seas, so a full disc reads as the moon and not a dot
            if (k > 0.6) {
                val sea = fill(Color.argb(46, 120, 104, 70))
                c.drawCircle(cx - r * 0.25f, cy - r * 0.2f, r * 0.22f, sea)
                c.drawCircle(cx + r * 0.3f, cy + r * 0.3f, r * 0.15f, sea)
            }
        }
        c.drawCircle(cx, cy, r, stroke(alpha(BRIGHT, 0.28f), s * 0.025f))
        return b
    }

    /** Aurora over a dark horizon: faint and low when the K index is quiet, taller and brighter as it rises. */
    fun aurora(px: Int, kp: Double?): Bitmap {
        val b = square(px); val c = Canvas(b); val s = b.width.toFloat()
        val t = ((kp ?: 0.0) / 9.0).coerceIn(0.0, 1.0).toFloat()
        val frame = Path().apply { addRoundRect(RectF(0f, s * 0.06f, s, s * 0.94f), s * 0.16f, s * 0.16f, Path.Direction.CW) }
        c.save()
        c.clipPath(frame)
        c.drawRect(0f, 0f, s, s, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, s, Color.rgb(9, 13, 32), Color.rgb(22, 38, 62), Shader.TileMode.CLAMP)
        })
        val star = fill(alpha(BRIGHT, 0.7f))
        for ((x, y) in listOf(0.16f to 0.2f, 0.42f to 0.14f, 0.7f to 0.24f, 0.86f to 0.16f, 0.3f to 0.34f)) c.drawCircle(s * x, s * y, s * 0.012f, star)
        // Curtains: each rises from the horizon and fades out upward. Storm levels add a magenta top.
        val base = s * 0.74f
        val green = Color.rgb(92, 255, 157)
        val top = if (t >= 5f / 9f) Color.rgb(255, 92, 200) else green
        val strength = 0.3f + 0.7f * t
        val curtains = listOf(0.18f to 0.75f, 0.38f to 1f, 0.6f to 0.85f, 0.82f to 0.6f)
        for ((x, tall) in curtains) {
            val h = s * (0.16f + 0.5f * t) * tall
            val w = s * 0.085f
            val lean = s * 0.05f
            val p = Path().apply {
                moveTo(s * x - w, base); lineTo(s * x - w + lean, base - h)
                lineTo(s * x + w + lean, base - h); lineTo(s * x + w, base); close()
            }
            c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, base - h, 0f, base,
                    intArrayOf(alpha(top, 0f), alpha(top, 0.55f * strength), alpha(green, 0.95f * strength)),
                    floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            })
        }
        // the ground the lights stand over
        val hill = Path().apply {
            moveTo(0f, s); lineTo(0f, s * 0.8f)
            quadTo(s * 0.3f, s * 0.68f, s * 0.55f, s * 0.78f)
            quadTo(s * 0.8f, s * 0.86f, s, s * 0.74f)
            lineTo(s, s); close()
        }
        c.drawPath(hill, fill(Color.rgb(5, 8, 14)))
        c.restore()
        return b
    }

    /** A compass with an arrow along the wind: tail where it comes from, head where it is going. North is the gold mark. */
    fun wind(px: Int, fromDeg: Int): Bitmap {
        val b = square(px); val c = Canvas(b); val s = b.width.toFloat()
        val cx = s / 2; val cy = s / 2; val r = s * 0.42f
        c.drawCircle(cx, cy, r, stroke(alpha(MUTED, 0.55f), s * 0.03f))
        for (i in 0 until 8) {
            c.save(); c.rotate(i * 45f, cx, cy)
            val long = i % 2 == 0
            c.drawLine(cx, cy - r, cx, cy - r + s * (if (long) 0.09f else 0.05f),
                stroke(if (i == 0) GOLD else alpha(MUTED, 0.8f), s * (if (i == 0) 0.05f else 0.025f)))
            c.restore()
        }
        c.save()
        c.rotate(fromDeg + 180f, cx, cy)   // drawn pointing up, then turned to the way the wind is heading
        val len = r * 0.62f
        c.drawLine(cx, cy + len, cx, cy - len * 0.55f, stroke(SKY, s * 0.07f))
        val head = Path().apply {
            moveTo(cx, cy - len); lineTo(cx - s * 0.13f, cy - len * 0.3f); lineTo(cx + s * 0.13f, cy - len * 0.3f); close()
        }
        c.drawPath(head, fill(SKY))
        c.restore()
        return b
    }

    /** A raindrop filled from the bottom to the chance of rain. */
    fun rain(px: Int, percent: Int?): Bitmap {
        val b = square(px); val c = Canvas(b); val s = b.width.toFloat()
        val cx = s / 2; val r = s * 0.27f; val mid = s * 0.62f; val tip = s * 0.08f; val bottom = mid + r
        val drop = Path().apply {
            moveTo(cx, tip)
            cubicTo(cx + s * 0.06f, s * 0.26f, cx + r, s * 0.42f, cx + r, mid)
            arcTo(RectF(cx - r, mid - r, cx + r, mid + r), 0f, 180f)
            cubicTo(cx - r, s * 0.42f, cx - s * 0.06f, s * 0.26f, cx, tip)
            close()
        }
        c.drawPath(drop, fill(alpha(SKY, 0.14f)))
        val p = (percent ?: 0).coerceIn(0, 100) / 100f
        if (p > 0f) {
            c.save(); c.clipPath(drop)
            c.drawRect(0f, bottom - (bottom - tip) * p, s, s, fill(alpha(SKY, 0.9f)))
            c.restore()
        }
        c.drawPath(drop, stroke(SKY, s * 0.045f))
        return b
    }

    /** Water with an arrow for where the tide is heading: up toward a high tide, down toward a low one. */
    fun tide(px: Int, rising: Boolean?): Bitmap {
        val b = square(px); val c = Canvas(b); val s = b.width.toFloat()
        fun wave(level: Float, amp: Float, shift: Float) = Path().apply {
            moveTo(0f, s)
            lineTo(0f, level)
            var x = 0f
            while (x <= s) {
                lineTo(x, level + amp * sin((x / s) * 2 * PI.toFloat() * 1.5f + shift))
                x += s / 24f
            }
            lineTo(s, s); close()
        }
        val frame = Path().apply { addRoundRect(RectF(0f, s * 0.06f, s, s * 0.94f), s * 0.16f, s * 0.16f, Path.Direction.CW) }
        c.save(); c.clipPath(frame)
        c.drawPath(wave(s * 0.6f, s * 0.05f, 1.2f), fill(alpha(SKY, 0.35f)))
        c.drawPath(wave(s * 0.68f, s * 0.045f, 0f), fill(alpha(SKY, 0.8f)))
        c.restore()
        if (rising != null) {
            val cx = s / 2; val y0 = s * 0.14f; val y1 = s * 0.5f
            val line = stroke(BRIGHT, s * 0.06f)
            c.drawLine(cx, y0, cx, y1, line)
            val tip = if (rising) y0 else y1
            val back = if (rising) y0 + s * 0.13f else y1 - s * 0.13f
            c.drawLine(cx, tip, cx - s * 0.12f, back, line)
            c.drawLine(cx, tip, cx + s * 0.12f, back, line)
        }
        return b
    }
}
