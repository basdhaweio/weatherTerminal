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
import kotlin.math.cos

/**
 * The bulletin's pictures, drawn for the reading they stand for rather than picked from a fixed set: a compass
 * arrow along the wind, a drop filled to the chance of rain, an aurora that grows with Kp, the moon lit as it is
 * tonight, and the tide as a curve with a dot for now. Each is a bitmap handed to an ImageView.
 */
object Icons {
    private val SKY = Color.rgb(0x4F, 0xC3, 0xF7)
    private val GOLD = Color.rgb(0xC8, 0x97, 0x4A)
    private val MUTED = Color.rgb(138, 155, 176)
    private val DAY_TILE = Color.rgb(0x14, 0x20, 0x2B)
    private val NIGHT_TILE = Color.rgb(0x0E, 0x17, 0x30)
    private val AURORA = Color.rgb(0x1D, 0x9E, 0x75)
    private val AURORA_PALE = Color.rgb(0x9F, 0xE1, 0xCB)
    private val HILLS = Color.rgb(0x06, 0x0A, 0x14)
    private val MOON = Color.rgb(0xEF, 0xE7, 0xD2)
    private val CRATER = Color.rgb(0xD8, 0xCD, 0xB2)
    private val UNLIT = Color.rgb(0x26, 0x30, 0x4A)
    private val WAVE = Color.rgb(0x18, 0x5F, 0xA5)

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = Paint.Style.STROKE; strokeWidth = width
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private fun alpha(color: Int, a: Float) = Color.argb((255 * a.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color))
    private fun bitmap(w: Int, h: Int) = Bitmap.createBitmap(w.coerceAtLeast(8), h.coerceAtLeast(8), Bitmap.Config.ARGB_8888)

    /** A dark rounded tile to draw on; everything after is clipped to it. The caller restores the canvas. */
    private fun tile(c: Canvas, w: Float, h: Float, color: Int) {
        val shape = Path().apply { addRoundRect(RectF(0f, 0f, w, h), h * 0.2f, h * 0.2f, Path.Direction.CW) }
        c.save()
        c.clipPath(shape)
        c.drawColor(color)
    }
    private fun stars(c: Canvas, s: Float, at: List<Pair<Float, Float>>) {
        val p = fill(alpha(Color.WHITE, 0.75f))
        for ((x, y) in at) c.drawCircle(s * x, s * y, s * 0.012f, p)
    }

    /** A compass with an arrow along the wind: tail where it comes from, head where it is going. North is the gold tick. */
    fun wind(px: Int, fromDeg: Int): Bitmap {
        val b = bitmap(px, px); val c = Canvas(b); val s = b.width.toFloat()
        tile(c, s, s, DAY_TILE)
        val cx = s / 2; val cy = s / 2; val r = s * 0.34f
        c.drawCircle(cx, cy, r, stroke(alpha(MUTED, 0.6f), s * 0.025f))
        for (i in 0 until 4) {
            c.save(); c.rotate(i * 90f, cx, cy)
            c.drawLine(cx, cy - r - s * 0.05f, cx, cy - r + s * 0.05f, stroke(if (i == 0) GOLD else alpha(MUTED, 0.9f), s * 0.035f))
            c.restore()
        }
        c.save()
        c.rotate(fromDeg + 180f, cx, cy)   // drawn pointing up, then turned to the way the wind is heading
        val len = r * 0.72f
        c.drawLine(cx, cy + len, cx, cy - len * 0.35f, stroke(SKY, s * 0.06f))
        c.drawPath(Path().apply {
            moveTo(cx, cy - len); lineTo(cx - s * 0.11f, cy - len * 0.15f); lineTo(cx + s * 0.11f, cy - len * 0.15f); close()
        }, fill(SKY))
        c.restore()
        c.restore()
        return b
    }

    /** A raindrop filled from the bottom to the chance of rain. */
    fun rain(px: Int, percent: Int?): Bitmap {
        val b = bitmap(px, px); val c = Canvas(b); val s = b.width.toFloat()
        tile(c, s, s, DAY_TILE)
        val cx = s / 2; val r = s * 0.22f; val mid = s * 0.6f; val tip = s * 0.16f; val bottom = mid + r
        val drop = Path().apply {
            moveTo(cx, tip)
            cubicTo(cx + s * 0.05f, s * 0.3f, cx + r, s * 0.44f, cx + r, mid)
            arcTo(RectF(cx - r, mid - r, cx + r, mid + r), 0f, 180f)
            cubicTo(cx - r, s * 0.44f, cx - s * 0.05f, s * 0.3f, cx, tip)
            close()
        }
        val p = (percent ?: 0).coerceIn(0, 100) / 100f
        if (p > 0f) {
            c.save(); c.clipPath(drop)
            c.drawRect(0f, bottom - (bottom - tip) * p, s, s, fill(SKY))
            c.restore()
        }
        c.drawPath(drop, stroke(SKY, s * 0.04f))
        c.restore()
        return b
    }

    /** Aurora over dark hills: faint and low when the K index is quiet, taller and brighter as it rises. */
    fun aurora(px: Int, kp: Double?): Bitmap {
        val b = bitmap(px, px); val c = Canvas(b); val s = b.width.toFloat()
        tile(c, s, s, NIGHT_TILE)
        stars(c, s, listOf(0.14f to 0.16f, 0.4f to 0.1f, 0.68f to 0.2f, 0.88f to 0.12f, 0.27f to 0.3f))
        val t = ((kp ?: 0.0) / 9.0).coerceIn(0.0, 1.0).toFloat()
        val base = s * 0.78f
        val strength = 0.35f + 0.65f * t
        // Curtains rise from the horizon and fade out upward; the pale ones sit between the green ones.
        val curtains = listOf(Triple(0.16f, 0.7f, AURORA), Triple(0.34f, 1f, AURORA_PALE), Triple(0.54f, 0.85f, AURORA),
            Triple(0.72f, 0.95f, AURORA_PALE), Triple(0.88f, 0.6f, AURORA))
        for ((x, tall, color) in curtains) {
            val h = s * (0.2f + 0.5f * t) * tall
            val w = s * 0.07f; val lean = s * 0.06f
            c.drawPath(Path().apply {
                moveTo(s * x - w, base); lineTo(s * x - w + lean, base - h)
                lineTo(s * x + w + lean, base - h); lineTo(s * x + w, base); close()
            }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, base - h, 0f, base,
                    intArrayOf(alpha(color, 0f), alpha(color, 0.6f * strength), alpha(color, strength)),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            })
        }
        c.drawPath(Path().apply {
            moveTo(0f, s); lineTo(0f, s * 0.82f)
            quadTo(s * 0.28f, s * 0.68f, s * 0.52f, s * 0.8f)
            quadTo(s * 0.78f, s * 0.9f, s, s * 0.74f)
            lineTo(s, s); close()
        }, fill(HILLS))
        c.restore()
        return b
    }

    /**
     * The moon's disc among a few stars. [lit] is the lit fraction, 0 to 1. A waxing moon is lit on the right as
     * seen from the northern hemisphere and on the left from the southern; a waning one the other way round.
     */
    fun moon(px: Int, lit: Double, waxing: Boolean, southern: Boolean): Bitmap {
        val b = bitmap(px, px); val c = Canvas(b); val s = b.width.toFloat()
        tile(c, s, s, NIGHT_TILE)
        stars(c, s, listOf(0.12f to 0.18f, 0.86f to 0.14f, 0.9f to 0.8f, 0.1f to 0.76f))
        val cx = s / 2; val cy = s / 2; val r = s * 0.31f
        c.drawCircle(cx, cy, r, fill(UNLIT))
        val k = lit.coerceIn(0.0, 1.0)
        if (k > 0.02) {
            // The lit part: the half facing the sun, less half an ellipse before the quarter, plus it after.
            val right = waxing != southern
            val shape = Path().apply { addRect(if (right) cx else cx - r, cy - r, if (right) cx + r else cx, cy + r, Path.Direction.CW) }
            val rx = (r * abs(1 - 2 * k)).toFloat()
            if (rx > 0.5f) {
                val terminator = Path().apply { addOval(RectF(cx - rx, cy - r, cx + rx, cy + r), Path.Direction.CW) }
                shape.op(terminator, if (k < 0.5) Path.Op.DIFFERENCE else Path.Op.UNION)
            }
            shape.op(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }, Path.Op.INTERSECT)
            c.save(); c.clipPath(shape)
            c.drawColor(MOON)
            val crater = fill(CRATER)
            c.drawCircle(cx - r * 0.3f, cy - r * 0.25f, r * 0.2f, crater)
            c.drawCircle(cx + r * 0.32f, cy + r * 0.28f, r * 0.15f, crater)
            c.drawCircle(cx + r * 0.2f, cy - r * 0.45f, r * 0.1f, crater)
            c.restore()
        }
        c.restore()
        return b
    }

    /**
     * The tide as a curve over the next hours, with a gold dot for now. [hoursToNext] is how long until the next
     * high ([nextIsHigh]) or low; without it the water is drawn level.
     */
    fun tide(w: Int, h: Int, nextIsHigh: Boolean?, hoursToNext: Double?): Bitmap {
        val b = bitmap(w, h); val c = Canvas(b); val fw = b.width.toFloat(); val fh = b.height.toFloat()
        tile(c, fw, fh, DAY_TILE)
        val mid = fh * 0.72f; val amp = fh * 0.17f
        val span = 12.42            // hours across the picture: one full tide
        val nowX = 0.22f            // where "now" sits, so a little of the past shows too
        val toNext = (hoursToNext ?: 3.1).coerceIn(0.0, 6.21)
        // Height at t hours from now: a cosine with its crest (or trough) at the next extreme.
        fun level(t: Double): Float {
            if (nextIsHigh == null) return mid
            val y = cos(PI * (t - toNext) / 6.21) * (if (nextIsHigh) 1 else -1)
            return mid - amp * y.toFloat()
        }
        val water = Path().apply {
            moveTo(0f, fh)
            var i = 0
            while (i <= 48) {
                val x = fw * i / 48f
                lineTo(x, level((x / fw - nowX) * span))
                i++
            }
            lineTo(fw, fh); close()
        }
        c.drawPath(water, fill(WAVE))
        val crest = Path().apply {
            var i = 0
            while (i <= 48) {
                val x = fw * i / 48f; val y = level((x / fw - nowX) * span)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
                i++
            }
        }
        c.drawPath(crest, stroke(alpha(SKY, 0.9f), fh * 0.05f))
        if (nextIsHigh != null) {
            val x = fw * nowX; val y = level(0.0)
            c.drawCircle(x, y, fh * 0.11f, fill(GOLD))
            c.drawCircle(x, y, fh * 0.11f, stroke(alpha(Color.WHITE, 0.8f), fh * 0.025f))
        }
        c.restore()
        return b
    }
}
