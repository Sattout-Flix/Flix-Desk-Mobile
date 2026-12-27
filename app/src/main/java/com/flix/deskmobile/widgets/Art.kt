package com.flix.deskmobile.widgets

import android.content.Context
import android.graphics.Bitmap
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.flix.deskmobile.R
import com.flix.deskmobile.Store
import com.flix.deskmobile.ui.girihPath
import com.flix.deskmobile.ui.glyph
import com.flix.deskmobile.ui.lightAt
import com.flix.deskmobile.ui.moonDay
import com.flix.deskmobile.ui.scene
import com.flix.deskmobile.ui.skyAt
import com.flix.deskmobile.ui.starPath

private val GOLD = Color(0xFFE8CB87)
private const val CENTRE = 0.501f
private val SHADE = Color(0xFF071226).copy(alpha = 0.45f)

/**
 * The app's drawings as pictures for a widget of [w] by [h] dp. A widget cannot load the app's
 * font or draw by itself, so the calligraphy is a picture too.
 */
class Art(private val c: Context, private val w: Int, private val h: Int, private val k: Float, private val english: Boolean, private val inkColor: Int, goldColor: Int, private val round: Float = 26f) {
    private val ink = Color(inkColor)
    private val gold = Color(goldColor)

    // Sharp enough, without passing the limit on what a widget may carry.
    private val d = c.resources.displayMetrics.density.coerceAtMost(2.6f)

    private fun picture(wide: Float, high: Float, draw: DrawScope.() -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap((wide * d).toInt().coerceIn(1, 1600), (high * d).toInt().coerceIn(1, 1600), Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(bitmap.width.toFloat(), bitmap.height.toFloat()), draw)
        return bitmap
    }

    fun sky(s: Store, look: Look): Bitmap {
        val times = s.times()
        val now = s.now().toEpochSecond() / 60
        val ground = Color(look.color or 0xFF000000.toInt())
        // Words stand at the start, the mosque at the far end; the small card has it below.
        val side = if (english) 0.76f else 0.24f
        val (scale, middle, floor) = when {
            look.kind == Kind.NEXT && look.style == 0 -> Triple(1f, CENTRE, 12f * k)
            look.kind == Kind.NEXT && look.style == 2 || look.kind == Kind.BATTERY && look.style != 1 -> Triple(0.5f, CENTRE, 6f)
            look.kind == Kind.NEXT && look.style == 3 -> Triple(0.3f, CENTRE, 34f * k)
            look.kind == Kind.CLOCK && look.style == 3 -> Triple(0.27f, CENTRE, 6f)
            look.kind == Kind.CLOCK && look.style == 4 -> Triple(0.45f, if (english) 0.85f else 0.15f, 10f)
            look.kind == Kind.SAYING || look.kind == Kind.TIMES && look.style == 4 || look.kind == Kind.CLOCK && look.style == 5 -> Triple(0.42f, CENTRE, 6f)
            look.kind == Kind.TIMES && look.style == 3 -> Triple(0.45f, side, 86f * k)
            look.kind == Kind.NEXT || look.kind == Kind.BATTERY -> Triple(0.19f, if (english) 0.645f else 0.355f, 8f)
            look.kind == Kind.TIMES && look.style == 0 -> Triple(0.52f, side, 78f * k)
            look.kind == Kind.TIMES -> Triple(0.5f, side, h - 88f * k)
            look.kind == Kind.CLOCK && look.style == 1 -> Triple(0.27f, if (english) 0.9f else 0.1f, 8f)
            else -> Triple(0.66f, if (english) 0.74f else 0.26f, 14f)
        }
        return picture(w.toFloat(), h.toFloat()) {
            // Never taller than its sky.
            val fit = minOf(scale, (h - floor) * d / (size.width / 400f * 184f))
            scene(size, skyAt(times, now), lightAt(times, now), moonDay(s), ground, fit, middle, floor * d,
                // On the small card the words are right above the dome, so the sun stays behind it.
                if (look.kind == Kind.NEXT && look.style == 0 || look.kind == Kind.CLOCK && look.style == 3) 88f else 150f)()
            // Behind words that lie over the picture it is dimmed.
            if (look.kind == Kind.TIMES && look.style == 4 || look.kind == Kind.CLOCK && look.style == 5) drawRect(Color.Black.copy(alpha = 0.58f))
            else if (look.kind == Kind.SAYING || look.kind == Kind.CLOCK && look.style == 3 || look.kind == Kind.NEXT && look.style == 2 || look.kind == Kind.BATTERY && look.style != 1) drawRect(Color.Black.copy(alpha = 0.38f))
            if (middle != CENTRE) drawRect(Brush.horizontalGradient(
                0f to SHADE, 0.6f to SHADE, 0.85f to Color.Transparent,
                startX = if (english) 0f else size.width, endX = if (english) size.width else 0f))
        }
    }

    /** A bound cover: the star pattern and a double gold line, on the chosen colour. */
    fun ornament(color: Int) = picture(w.toFloat(), h.toFloat()) {
        val base = Color(color or 0xFF000000.toInt())
        drawRect(base)
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.35f))))
        drawPath(girihPath(size, 40 * d), GOLD.copy(alpha = 0.13f), style = Stroke(d))
        for ((inset, width, alpha) in listOf(Triple(1.2f, 2f, 0.85f), Triple(6f, 1f, 0.4f))) {
            val i = inset * d
            drawRoundRect(GOLD.copy(alpha = alpha), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius((round - inset).coerceAtLeast(0f) * d), Stroke(width * d))
        }
    }

    /** The body of the glass; how clear it is comes from the widget's transparency. */
    fun glass(frame: Int, color: Int) = picture(w.toFloat(), h.toFloat()) {
        val base = Color(color or 0xFF000000.toInt())
        when (frame) {
            FROST -> {
                drawRect(Brush.linearGradient(listOf(Color.White, Color(0xFFDDE5F4), Color(0xFFF4F7FD))))
                // The grain of frosted glass.
                val random = kotlin.random.Random(7)
                repeat((size.width * size.height / (22 * d * d)).toInt()) {
                    drawCircle(if (it % 2 == 0) Color.White else Color(0xFF9FB0CC).copy(alpha = 0.35f), 0.5f * d, Offset(random.nextFloat() * size.width, random.nextFloat() * size.height))
                }
            }
            TINT -> drawRect(Brush.linearGradient(listOf(lerp(base, Color.Black, 0.40f), lerp(base, Color.Black, 0.55f), lerp(base, Color.Black, 0.70f))))
            else -> drawRect(Brush.linearGradient(listOf(lerp(base, Color.White, 0.22f), base, lerp(base, Color.Black, 0.3f))))
        }
    }

    /** What the light does on it: a bright edge, a glow under the top edge and a slanted streak. */
    fun shine(frame: Int) = picture(w.toFloat(), h.toFloat()) {
        val round = CornerRadius((round - 1).coerceAtLeast(0f) * d)
        val strong = if (frame == FROST) 1f else 0.8f
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.Transparent), endY = minOf(size.height * 0.45f, 60 * d)))
        val streak = Path().apply {
            moveTo(size.width * 0.58f, 0f); lineTo(size.width * 0.82f, 0f)
            lineTo(size.width * 0.82f - size.height * 0.7f, size.height); lineTo(size.width * 0.58f - size.height * 0.7f, size.height); close()
        }
        drawPath(streak, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.02f))))
        val i = 0.8f * d
        drawRoundRect(
            Brush.linearGradient(listOf(Color.White.copy(alpha = strong), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = strong * 0.55f))),
            Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), round, style = Stroke(1.5f * d),
        )
    }

    /** A cream page with the double gold line of a mushaf. */
    fun page() = picture(w.toFloat(), h.toFloat()) {
        drawRect(Brush.linearGradient(listOf(Color(0xFFFBF5E4), Color(0xFFEFE3C6))))
        for ((inset, width, alpha) in listOf(Triple(5f, 2f, 0.9f), Triple(10f, 1f, 0.5f))) {
            val i = inset * d
            drawRoundRect(Color(0xFF9A7224).copy(alpha = alpha), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius((round - inset).coerceAtLeast(0f) * d), Stroke(width * d))
        }
    }

    /** Nothing but its edge. */
    fun outline() = picture(w.toFloat(), h.toFloat()) {
        drawRoundRect(Color.White.copy(alpha = 0.67f), Offset(d, d), Size(size.width - 2 * d, size.height - 2 * d), CornerRadius((round - 1).coerceAtLeast(0f) * d), Stroke(2 * d))
    }

    /** The day as a line over the columns, filled up to now. */
    fun dayLine(times: List<java.time.ZonedDateTime>, now: java.time.ZonedDateTime, color: Int) = picture(w - 20f, 22f) {
        val t = now.toEpochSecond()
        val at = times.map { it.toEpochSecond() }
        val done = at.indexOfLast { it <= t }
        val place = when {
            done < 0 -> 0f
            done == at.lastIndex -> done.toFloat()
            else -> done + (t - at[done]).toFloat() / (at[done + 1] - at[done])
        }
        fun x(column: Float) = ((column + 0.5f) / times.size * size.width).let { if (english) it else size.width - it }
        drawLine(ink.copy(alpha = 0.28f), Offset(x(0f), center.y), Offset(x(times.lastIndex.toFloat()), center.y), 3 * d, StrokeCap.Round)
        if (done >= 0) drawLine(Color(color), Offset(x(0f), center.y), Offset(x(place), center.y), 3 * d, StrokeCap.Round)
        for (i in times.indices) drawCircle(if (i <= done) Color(color) else ink.copy(alpha = 0.75f), 4 * d, Offset(x(i.toFloat()), center.y))
        if (done in 0 until times.lastIndex) {
            drawCircle(gold.copy(alpha = 0.35f), 9 * d, Offset(x(place), center.y))
            drawCircle(gold, 5.5f * d, Offset(x(place), center.y))
        }
    }

    /** A battery, filled to [level]. */
    fun cell(level: Int, color: Int) = picture(130f, 64f) {
        val body = Size(116 * d, 60 * d)
        drawRoundRect(ink.copy(alpha = 0.85f), Offset(2 * d, 2 * d), body, CornerRadius(16 * d), Stroke(3 * d))
        drawRoundRect(ink.copy(alpha = 0.85f), Offset(121 * d, 21 * d), Size(6 * d, 22 * d), CornerRadius(3 * d))
        val inner = body.width - 14 * d
        drawRoundRect(Color(color), Offset(9 * d, 9 * d), Size(maxOf(inner * level / 100, 12 * d), body.height - 14 * d), CornerRadius(10 * d))
    }

    /** The whole widget as a glass of water, filled to [level]. */
    fun wave(level: Int, color: Int) = picture(w.toFloat(), h.toFloat()) {
        val top = size.height * (1 - level / 100f * 0.92f)
        for ((shift, alpha) in listOf(2f to 0.35f, 0f to 0.75f)) {
            val water = Path().apply {
                moveTo(0f, size.height)
                var x = 0f
                while (x <= size.width) { lineTo(x, top + kotlin.math.sin(x / size.width * 6.28f + shift) * 5 * d); x += 4 * d }
                lineTo(size.width, size.height); close()
            }
            drawPath(water, Brush.verticalGradient(listOf(Color(color).copy(alpha = alpha), lerp(Color(color), Color.Black, 0.35f).copy(alpha = alpha)), startY = top))
        }
    }

    fun icon(name: String) = picture(24f, 24f) { glyph(name, gold) }

    fun rule() = picture(220f, 16f) {
        val gap = 15 * d
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, gold), 0f, center.x - gap), Offset(0f, center.y), Offset(center.x - gap, center.y), d)
        drawLine(Brush.horizontalGradient(listOf(gold, Color.Transparent), center.x + gap, size.width), Offset(center.x + gap, center.y), Offset(size.width, center.y), d)
        drawPath(starPath(center, 6 * d), gold)
    }

    fun ring(level: Int, color: Int, thick: Float = 11f) = picture(150f, 150f) {
        val inset = 9 * d
        val box = Size(size.width - 2 * inset, size.height - 2 * inset)
        drawArc(ink.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(thick * d))
        drawArc(Color(color), -90f, 3.6f * level, false, Offset(inset, inset), box, style = Stroke(thick * d, cap = StrokeCap.Round))
    }

    private fun turn(angle: Float, r: Float, at: Offset) = Math.toRadians(angle.toDouble()).let { Offset(at.x + (kotlin.math.sin(it) * r).toFloat(), at.y - (kotlin.math.cos(it) * r).toFloat()) }

    /** The face of a clock with hands. */
    fun dial(color: Int) = picture(150f, 150f) {
        val r = size.minDimension / 2 - 2 * d
        drawCircle(ink.copy(alpha = 0.07f), r)
        drawCircle(ink.copy(alpha = 0.35f), r, style = Stroke(1.6f * d))
        for (k in 0 until 60) {
            val hour = k % 5 == 0
            val main = k % 15 == 0
            drawLine(if (main) Color(color) else ink.copy(alpha = if (hour) 0.9f else 0.3f), turn(k * 6f, r - (if (hour) 13 else 8) * d, center), turn(k * 6f, r - 5 * d, center), (if (main) 4f else if (hour) 2.6f else 1.2f) * d, StrokeCap.Round)
        }
    }

    /** A hand as the clock wants it: a picture as large as the face, pointing up from its middle. */
    fun hand(long: Float, thick: Float, color: Int) = picture(150f, 150f) {
        drawLine(Color(color), Offset(center.x, center.y + 10 * d), Offset(center.x, center.y - size.height * long), thick * d, StrokeCap.Round)
        drawCircle(Color(color), 6 * d)
        drawCircle(Color.Black.copy(alpha = 0.55f), 2.4f * d)
    }

    /** From the last prayer to the next one, as the sun goes over the sky. */
    fun arc(part: Float, color: Int, next: String) = picture(170f, 170f) {
        val inset = 14 * d
        val box = Size(size.width - 2 * inset, size.height - 2 * inset)
        val way = if (english) 1f else -1f
        val from = if (english) 150f else 30f
        drawArc(ink.copy(alpha = 0.2f), from, way * 240f, false, Offset(inset, inset), box, style = Stroke(8 * d, cap = StrokeCap.Round))
        drawArc(Color(color), from, way * 240f * part.coerceIn(0.005f, 1f), false, Offset(inset, inset), box, style = Stroke(8 * d, cap = StrokeCap.Round))
        val spot = turn(from + way * 240f * part + 90f, box.width / 2, center)
        drawCircle(gold.copy(alpha = 0.35f), 13 * d, spot)
        drawCircle(gold, 8 * d, spot)
        val s = 22 * d
        drawContext.canvas.save()
        drawContext.canvas.translate(center.x - s / 2, inset + 14 * d)
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, drawContext.canvas, Size(s, s)) { glyph(next, gold) }
        drawContext.canvas.restore()
    }

    /** All twenty-four hours as a ring, midnight at the bottom: a point for each prayer, a longer mark for now. */
    fun dayRing(times: List<java.time.ZonedDateTime>, now: java.time.ZonedDateTime, next: java.time.ZonedDateTime, color: Int) = picture(170f, 170f) {
        val r = size.minDimension / 2 - 12 * d
        fun angle(t: java.time.ZonedDateTime) = (t.hour * 60 + t.minute) / 4f + 180f
        drawCircle(ink.copy(alpha = 0.2f), r, style = Stroke(5 * d))
        val start = angle(now)
        val sweep = (angle(next) - start + 720f) % 360f
        drawArc(Color(color), start - 90f, sweep, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(5 * d, cap = StrokeCap.Round))
        for (t in times) drawCircle(if (t.toLocalTime() == next.toLocalTime()) Color(color) else ink, (if (t.toLocalTime() == next.toLocalTime()) 7 else 4.5f.toInt()) * d, turn(angle(t), r, center))
        drawLine(gold, turn(start, r - 8 * d, center), turn(start, r + 8 * d, center), 4 * d, StrokeCap.Round)
    }

    private fun paint(sp: Float, color: Int) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = sp * d
        if (!english) typeface = c.resources.getFont(R.font.amiri_quran) else isFakeBoldText = true
    }

    /** One word in the mushaf's hand, trimmed to the letters. */
    fun word(text: String, sp: Float): Bitmap {
        val p = paint(sp, inkColor)
        val wide = (p.measureText(text) + 8 * d).toInt()
        val bitmap = Bitmap.createBitmap(wide, (sp * 1.5f * d).toInt(), Bitmap.Config.ARGB_8888)
        bitmap.density = (d * 160).toInt()
        android.graphics.Canvas(bitmap).drawText(text, 4 * d, sp * 1.02f * d, p)
        return bitmap
    }

    /** A verse at the largest size that fits the box. */
    fun verse(text: String, wide: Int, high: Int, start: Boolean, scale: Float = 1f): Bitmap {
        val width = (wide.coerceAtLeast(60) * d).toInt()
        val height = (high.coerceAtLeast(24) * d).toInt()
        fun set(sp: Float) = paint(sp, inkColor).let {
            StaticLayout.Builder.obtain(text, 0, text.length, it, width).setAlignment(if (start) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false).setLineSpacing(0f, 0.86f).build()
        }
        var sp = 30f
        while (sp > 11f && set(sp).height > height) sp -= 1f
        // Smaller at will; larger only as long as it fits.
        if (scale < 1f) sp = (sp * scale).coerceAtLeast(9f) else if (sp == 30f) while (sp < 30f * scale && set(sp + 1f).height <= height) sp += 1f
        val layout = set(sp)
        val bitmap = Bitmap.createBitmap(width, maxOf(layout.height, 1), Bitmap.Config.ARGB_8888)
        layout.draw(android.graphics.Canvas(bitmap))
        return bitmap
    }
}
