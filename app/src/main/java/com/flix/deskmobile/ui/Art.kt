package com.flix.deskmobile.ui

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.R
import com.flix.deskmobile.prayer.Prayer
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The mushaf's hand: verses, surah names and prayer names. */
val naskh = FontFamily(Font(R.font.amiri_quran))

val Glass.gold get() = if (dark) Color(0xFFE3C27A) else Color(0xFF7A5510)

@Composable
fun Naskh(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Color.Unspecified, align: TextAlign = TextAlign.Start, lines: Int = 1) = Text(
    text,
    // The font reserves a tall line for stacked marks; one line of a heading is measured from its baseline instead.
    if (lines > 1) modifier else modifier.layout { m, c ->
        val p = m.measure(c)
        layout(p.width, (size * 1.5f).sp.roundToPx()) { p.place(0, (size * 1.02f).sp.roundToPx() - p[FirstBaseline]) }
    },
    color = color, fontSize = size.sp, fontFamily = naskh, textAlign = align, maxLines = lines, softWrap = lines > 1,
    style = TextStyle(lineHeight = (size * 1.55f).sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)),
)

// ---------- Geometry ----------

/** The eight-pointed star of two crossed squares. */
fun starPath(c: Offset, r: Float) = Path().apply {
    for (k in 0 until 16) {
        val radius = if (k % 2 == 0) r else r * 0.7654f
        val a = k * PI / 8
        val x = c.x + radius * cos(a).toFloat()
        val y = c.y + radius * sin(a).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Star-and-cross tiling: the stars touch at their tips and leave crosses between them. */
fun Modifier.girih(color: Color, tile: Dp = 46.dp, fade: Boolean = true) = drawWithCache {
    val lines = girihPath(size, tile.toPx())
    val brush = if (fade) Brush.verticalGradient(listOf(color, color.copy(alpha = 0f))) else SolidColor(color)
    onDrawBehind { clipRectSafe { drawPath(lines, brush, style = Stroke(1.dp.toPx())) } }
}

fun girihPath(size: Size, step: Float): Path {
    val lines = Path()
    var y = 0f
    while (y < size.height + step) {
        var x = 0f
        while (x < size.width + step) {
            lines.addPath(starPath(Offset(x, y), step / 2))
            lines.addPath(starPath(Offset(x, y), step / 4.6f))
            x += step
        }
        y += step
    }
    return lines
}

private inline fun DrawScope.clipRectSafe(block: DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.clipRect(0f, 0f, size.width, size.height)
    block()
    drawContext.canvas.restore()
}

/** A number inside the star, the way a mushaf marks its parts. */
@Composable
fun Medallion(text: String, size: Dp = 46.dp, color: Color = LocalGlass.current.gold) {
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawPath(starPath(center, r * 0.98f), color.copy(alpha = 0.14f))
            drawPath(starPath(center, r * 0.98f), color, style = Stroke(1.4.dp.toPx(), join = StrokeJoin.Round))
            drawCircle(color.copy(alpha = 0.5f), r * 0.62f, style = Stroke(0.8.dp.toPx()))
        }
        Text(text, color = color, fontSize = (size.value * if (text.length > 2) 0.27f else 0.33f).sp, maxLines = 1)
    }
}

/** A gold rule with a star in the middle. */
@Composable
fun Rule(modifier: Modifier = Modifier, color: Color = LocalGlass.current.gold) {
    Canvas(modifier.fillMaxWidth().height(18.dp)) {
        val gap = 16.dp.toPx()
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, color), 0f, center.x - gap), Offset(size.width * 0.12f, center.y), Offset(center.x - gap, center.y), 1.dp.toPx())
        drawLine(Brush.horizontalGradient(listOf(color, Color.Transparent), center.x + gap, size.width), Offset(center.x + gap, center.y), Offset(size.width * 0.88f, center.y), 1.dp.toPx())
        drawPath(starPath(center, 7.dp.toPx()), color)
    }
}

// ---------- Sky ----------

data class Sky(val top: Color, val mid: Color, val low: Color, val stars: Float)

val NIGHT = Sky(Color(0xFF040716), Color(0xFF0C1840), Color(0xFF2A3F80), 1f)
val FAJR = Sky(Color(0xFF0A1136), Color(0xFF34386F), Color(0xFFD98A72), 0.6f)
val DAWN = Sky(Color(0xFF1D3F73), Color(0xFF6A7FA8), Color(0xFFF7C489), 0f)
val DAY = Sky(Color(0xFF0D458A), Color(0xFF2B76C0), Color(0xFF9CCBEA), 0f)
val GOLDEN = Sky(Color(0xFF233E69), Color(0xFFA65E56), Color(0xFFF3BC62), 0f)
val SUNSET = Sky(Color(0xFF170F3D), Color(0xFF702A5E), Color(0xFFF07C40), 0.25f)

fun skyOf(p: Prayer) = when (p) {
    Prayer.FAJR -> FAJR; Prayer.SUNRISE -> DAWN; Prayer.DHUHR -> DAY
    Prayer.ASR -> GOLDEN; Prayer.MAGHRIB -> SUNSET; Prayer.ISHA -> NIGHT
}

private fun minute(t: ZonedDateTime) = t.toEpochSecond() / 60

/** The sky of this very minute, blended between the day's prayer times. */
fun skyAt(times: List<ZonedDateTime>, now: Long): Sky {
    val (f, s, _, a, m) = times.map(::minute)
    val i = minute(times[5])
    val keys = listOf(f - 45 to NIGHT, f to FAJR, s to DAWN, s + 75 to DAY, a to DAY, maxOf(a + 5, m - 50) to GOLDEN, m to SUNSET, i to NIGHT)
    val next = keys.indexOfFirst { it.first > now }
    if (next <= 0) return NIGHT
    val (t0, from) = keys[next - 1]
    val (t1, to) = keys[next]
    val x = (now - t0).toFloat() / (t1 - t0)
    return Sky(lerp(from.top, to.top, x), lerp(from.mid, to.mid, x), lerp(from.low, to.low, x), from.stars + (to.stars - from.stars) * x)
}

/** Where the sun or the moon stands: [at] runs from rising (0) to setting (1). */
data class Light(val sun: Boolean, val at: Float)

fun lightAt(times: List<ZonedDateTime>, now: Long): Light {
    val rise = minute(times[1])
    val set = minute(times[4])
    if (now in rise..set) return Light(true, (now - rise).toFloat() / (set - rise))
    val night = 1440f - (set - rise)
    val since = if (now > set) now - set else now + 1440 - set
    return Light(false, (since / night).coerceIn(0f, 1f))
}

private fun Path.dome(cx: Float, base: Float, w: Float, h: Float) {
    moveTo(cx - w / 2, base)
    cubicTo(cx - w * 0.64f, base - h * 0.48f, cx - w * 0.2f, base - h * 0.7f, cx, base - h)
    cubicTo(cx + w * 0.2f, base - h * 0.7f, cx + w * 0.64f, base - h * 0.48f, cx + w / 2, base)
    close()
}

private fun Path.block(cx: Float, base: Float, w: Float, h: Float) = 
    // Same direction as the domes, or their overlap would cancel out.
    addRect(Rect(cx - w / 2, base - h, cx + w / 2, base), Path.Direction.Clockwise)

private fun Path.minaret(cx: Float, base: Float, w: Float, h: Float) {
    block(cx, base, w, h * 0.6f)
    block(cx, base - h * 0.58f, w * 1.75f, h * 0.03f)
    block(cx, base - h * 0.6f, w * 0.74f, h * 0.2f)
    block(cx, base - h * 0.79f, w * 1.35f, h * 0.022f)
    dome(cx, base - h * 0.81f, w * 0.8f, h * 0.15f)
    block(cx, base - h * 0.94f, w * 0.12f, h * 0.06f)
}

private fun Path.arch(cx: Float, base: Float, w: Float, h: Float) {
    moveTo(cx - w / 2, base)
    lineTo(cx - w / 2, base - h * 0.55f)
    quadraticTo(cx - w / 2, base - h * 0.85f, cx, base - h)
    quadraticTo(cx + w / 2, base - h * 0.85f, cx + w / 2, base - h * 0.55f)
    lineTo(cx + w / 2, base)
    close()
}

/** The lit part of the moon on a given day of the hijri month. */
internal fun moon(c: Offset, r: Float, day: Int): Path {
    val age = (day.coerceIn(2, 28)) / 29.5
    val k = cos(2 * PI * age).toFloat()
    val waxing = age < 0.5
    val side = if (waxing) 1f else -1f
    val inner = Rect(c.x - r * kotlin.math.abs(k), c.y - r, c.x + r * kotlin.math.abs(k), c.y + r)
    return Path().apply {
        arcTo(Rect(c, r), -90f, 180f * side, true)
        arcTo(inner, 90f, if (k > 0) -180f * side else 180f * side, false)
        close()
    }
}

/**
 * A sky with a mosque on the horizon that melts into [ground].
 * The mosque keeps its size by width, so it sits at the bottom of any height.
 */
@Composable
fun SkyScene(sky: Sky, light: Light, moonDay: Int, ground: Color, modifier: Modifier = Modifier, scale: Float = 1f, middle: Float = 0.5f, arc: Float = 150f) {
    Spacer(modifier.drawWithCache {
        val paint = scene(size, sky, light, moonDay, ground, scale, middle, arc = arc)
        onDrawBehind { paint() }
    })
}

/** The drawing itself, apart from any screen, so the widgets can use it. [floor] is how deep the ground is; 0 lets it fade out. */
fun scene(size: Size, sky: Sky, light: Light, moonDay: Int, ground: Color, scale: Float = 1f, middle: Float = 0.5f, floor: Float = 0f, arc: Float = 150f): DrawScope.() -> Unit {
        val u = size.width / 400f * scale
        val cx = size.width * middle
        val base = size.height - if (floor > 0f) floor else 30f * u
        val back = Path()
        listOf(-190f to 40f, -128f to 58f, 136f to 52f, 196f to 44f).forEach { (x, w) ->
            back.block(cx + x * u, base, w * u, 34f * u)
            back.dome(cx + x * u, base - 33f * u, w * 0.7f * u, w * 0.62f * u)
        }
        back.minaret(cx - 160f * u, base, 7f * u, 104f * u)
        back.minaret(cx + 166f * u, base, 7f * u, 96f * u)

        val front = Path().apply {
            block(cx, base + 1f, 230f * u, 46f * u)
            block(cx, base, 300f * u, 26f * u)
            block(cx, base - 45f * u, 104f * u, 18f * u)
            dome(cx, base - 62f * u, 108f * u, 82f * u)
            block(cx, base - 140f * u, 1.8f * u, 20f * u)
            for (s in listOf(-1f, 1f)) {
                dome(cx + s * 84f * u, base - 45f * u, 44f * u, 36f * u)
                block(cx + s * 84f * u, base - 78f * u, 1.4f * u, 9f * u)
                dome(cx + s * 136f * u, base - 25f * u, 24f * u, 20f * u)
                minaret(cx + s * 114f * u, base, 12f * u, 176f * u)
            }
        }
        val crescent = Path.combine(PathOperation.Difference,
            Path().apply { addOval(Rect(Offset(cx, base - 165f * u), 6.5f * u)) },
            Path().apply { addOval(Rect(Offset(cx + 2.6f * u, base - 167f * u), 5.6f * u)) })
        val windows = Path().apply {
            for (k in -4..4) arch(cx + k * 22f * u, base, 12f * u, (if (k == 0) 34f else 26f) * u)
            for (k in -2..2) arch(cx + k * 18f * u, base - 48f * u, 6f * u, 11f * u)
        }
        val glow = lerp(Color.White.copy(alpha = 0.10f), Color(0xFFFFC765), (sky.stars * 3.4f).coerceIn(0f, 1f))
        val random = java.util.Random(7)
        // Small and faint, so none is taken for a dot beside the figures.
        val stars = List(if (floor > 0f) 45 else 90) { Triple(Offset(random.nextFloat() * size.width, random.nextFloat() * size.height * 0.72f), 0.35f + random.nextFloat() * 0.75f, 0.25f + random.nextFloat() * 0.6f) }

        // With the mosque to one side its sky goes with it, clear of the words on the other.
        val spot = Offset(if (middle == 0.5f) size.width * (0.9f - 0.8f * light.at) else cx + (0.4f - 0.8f * light.at) * 330f * u, base - 26f * u - sin(PI * light.at).toFloat() * arc * u)
        val far = lerp(sky.low, ground, 0.42f)
        return {
            drawRect(Brush.verticalGradient(0f to sky.top, 0.55f to sky.mid, 1f to sky.low, endY = base), size = Size(size.width, base))
            if (sky.stars > 0f) stars.forEach { (at, r, a) -> drawCircle(Color.White.copy(alpha = a * sky.stars), r.dp.toPx(), at) }
            val r = 17f * u
            if (light.sun) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9B8).copy(alpha = 0.75f), Color.Transparent), spot, r * 6), r * 6, spot)
                drawCircle(Color(0xFFFFF4D6), r, spot)
            } else {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFDDE6FF).copy(alpha = 0.32f), Color.Transparent), spot, r * 4), r * 4, spot)
                drawPath(moon(spot, r * 0.9f, moonDay), Color(0xFFFFF6DF))
            }
            drawPath(back, far)
            // On a light page the walls take some of the sky, or they would look cut out of paper.
            val walls = if (ground.luminance() < 0.5f) SolidColor(ground)
                else Brush.verticalGradient(listOf(lerp(sky.mid, ground, 0.45f), ground), base - 170f * u, base)
            drawPath(front, walls)
            drawPath(crescent, walls)
            drawPath(windows, glow)
            // The ground thins out, so the scene has no lower edge.
            if (floor > 0f) drawRect(ground, Offset(0f, base - 1f), Size(size.width, floor + 1f))
            else drawRect(Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), base + 2f * u, size.height), Offset(0f, base), Size(size.width, size.height - base))
        }
}

// ---------- Small line icons ----------

@Composable
fun Glyph(name: String, color: Color, size: Dp = 26.dp) = Canvas(Modifier.size(size)) { glyph(name, color) }

/** Drawn on a 24-unit square. */
fun DrawScope.glyph(name: String, color: Color) {
    val u = size.minDimension / 24f
    val line = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    fun seg(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, p(x1, y1), p(x2, y2), line.width, StrokeCap.Round)
    fun path(fill: Boolean = false, build: Path.() -> Unit) = Path().apply(build).let { if (fill) drawPath(it, color) else drawPath(it, color, style = line) }
    fun crescent(x: Float, y: Float, r: Float) = drawPath(Path.combine(PathOperation.Difference,
        Path().apply { addOval(Rect(p(x, y), r * u)) }, Path().apply { addOval(Rect(p(x + r * 0.5f, y - r * 0.3f), r * 0.85f * u)) }), color)
    fun rays(x: Float, y: Float, from: Float, to: Float, start: Int, end: Int) {
        for (d in start..end step 45) {
            val a = d * PI / 180
            seg(x + from * cos(a).toFloat(), y + from * sin(a).toFloat(), x + to * cos(a).toFloat(), y + to * sin(a).toFloat())
        }
    }
    fun halfSun(y: Float) = drawArc(color, 180f, 180f, false, p(7.5f, y - 4.5f), Size(9 * u, 9 * u), style = line)
    when (name) {
        "FAJR" -> { crescent(12f, 9f, 5.4f); seg(3f, 18f, 21f, 18f); seg(7f, 21.5f, 17f, 21.5f) }
        "SUNRISE" -> { halfSun(17f); rays(12f, 17f, 7.2f, 9.6f, 180, 360); seg(3f, 20.5f, 21f, 20.5f) }
        "DHUHR" -> { drawCircle(color, 4.4f * u, p(12f, 12f), style = line); rays(12f, 12f, 7.4f, 10f, 0, 315) }
        "ASR" -> { drawCircle(color, 3.8f * u, p(12f, 10f), style = line); rays(12f, 10f, 6.4f, 8.4f, 180, 360); seg(3f, 20f, 21f, 20f) }
        "MAGHRIB" -> { halfSun(15f); seg(3f, 15f, 21f, 15f); seg(6f, 18.5f, 18f, 18.5f); seg(9f, 22f, 15f, 22f) }
        "ISHA" -> { crescent(11f, 13f, 8f); drawPath(starPath(p(18.5f, 6f), 2.6f * u), color) }
        "mosque" -> {
            path { moveTo(4f * u, 21f * u); lineTo(4f * u, 14.5f * u); lineTo(17f * u, 14.5f * u); lineTo(17f * u, 21f * u) }
            path { moveTo(5.5f * u, 14.5f * u); cubicTo(4f * u, 10f * u, 9f * u, 8.6f * u, 10.5f * u, 5.5f * u); cubicTo(12f * u, 8.6f * u, 17f * u, 10f * u, 15.5f * u, 14.5f * u) }
            seg(20.5f, 21f, 20.5f, 7f); seg(20.5f, 3.6f, 20.5f, 4.2f); seg(2f, 21f, 22f, 21f); seg(10.5f, 21f, 10.5f, 18f); seg(10.5f, 2.6f, 10.5f, 3.2f)
        }
        "quran" -> {
            path { moveTo(12f * u, 7f * u); cubicTo(9f * u, 4.4f * u, 5.5f * u, 4.4f * u, 2.8f * u, 5.4f * u); lineTo(2.8f * u, 18.6f * u); cubicTo(5.5f * u, 17.6f * u, 9f * u, 17.6f * u, 12f * u, 20f * u); close() }
            path { moveTo(12f * u, 7f * u); cubicTo(15f * u, 4.4f * u, 18.5f * u, 4.4f * u, 21.2f * u, 5.4f * u); lineTo(21.2f * u, 18.6f * u); cubicTo(18.5f * u, 17.6f * u, 15f * u, 17.6f * u, 12f * u, 20f * u) }
        }
        "beads" -> {
            for (k in 0 until 10) { val a = k * PI / 5 - PI / 2; drawCircle(color, 1.7f * u, p(12f + 6.8f * cos(a).toFloat(), 9.4f + 6.8f * sin(a).toFloat())) }
            seg(12f, 18f, 12f, 22f)
        }
        // Two hands raised in prayer.
        "dua" -> for (s in listOf(-1f, 1f)) path {
            fun x(v: Float) = (12f + s * (12f - v)) * u
            moveTo(x(11f), 20.6f * u); cubicTo(x(7f), 20.2f * u, x(4.7f), 16.6f * u, x(4.3f), 12.4f * u); lineTo(x(3.7f), 8f * u)
            cubicTo(x(3.6f), 6.5f * u, x(5.5f), 6.2f * u, x(5.9f), 7.6f * u); lineTo(x(7.1f), 11.8f * u); lineTo(x(8.1f), 4.9f * u)
            cubicTo(x(8.4f), 3.4f * u, x(10.4f), 3.6f * u, x(10.4f), 5f * u); lineTo(x(11f), 13.4f * u); close()
        }
        "lantern" -> {
            drawCircle(color, 1.5f * u, p(12f, 3.4f), style = line)
            path { moveTo(8f * u, 8.4f * u); lineTo(12f * u, 5.2f * u); lineTo(16f * u, 8.4f * u); close() }
            path { moveTo(8f * u, 8.4f * u); lineTo(6.4f * u, 13f * u); lineTo(8.6f * u, 18.2f * u); lineTo(15.4f * u, 18.2f * u); lineTo(17.6f * u, 13f * u); lineTo(16f * u, 8.4f * u) }
            seg(7.6f, 21.2f, 16.4f, 21.2f); drawCircle(color, 1.9f * u, p(12f, 13.4f))
        }
        "widget" -> {
            drawRoundRect(color, p(5.4f, 2.4f), Size(13.2f * u, 19.2f * u), androidx.compose.ui.geometry.CornerRadius(3f * u), line)
            drawRoundRect(color, p(8f, 5.4f), Size(8f * u, 5.4f * u), androidx.compose.ui.geometry.CornerRadius(1.4f * u))
            for (x in listOf(8f, 12.8f)) drawRoundRect(color, p(x, 13.4f), Size(3.2f * u, 3.2f * u), androidx.compose.ui.geometry.CornerRadius(1f * u))
        }
        "notch" -> {
            drawRoundRect(color, p(2.6f, 7f), Size(18.8f * u, 10f * u), androidx.compose.ui.geometry.CornerRadius(5f * u), line)
            drawCircle(color, 2.1f * u, p(12f, 12f)); seg(6.4f, 10.4f, 6.4f, 13.6f); seg(17.6f, 11.2f, 17.6f, 12.8f)
        }
        "friend" -> {
            drawRoundRect(color, p(4f, 4.4f), Size(16f * u, 16f * u), androidx.compose.ui.geometry.CornerRadius(7.6f * u), line)
            for (x in listOf(9f, 15f)) drawCircle(color, 1.25f * u, p(x, 11.6f))
            path(true) { moveTo(9.6f * u, 15f * u); quadraticTo(12f * u, 17f * u, 14.4f * u, 15f * u) }
            path(true) { moveTo(12f * u, 4.4f * u); quadraticTo(11.4f * u, 1.8f * u, 14.4f * u, 2.2f * u) }
        }
        "more" -> for (x in listOf(4f, 13.4f)) for (y in listOf(4f, 13.4f)) drawRoundRect(color, p(x, y), Size(6.6f * u, 6.6f * u), androidx.compose.ui.geometry.CornerRadius(2f * u), line)
        "qibla" -> { drawCircle(color, 9.4f * u, p(12f, 12f), style = line); path(true) { moveTo(12f * u, 5.4f * u); lineTo(15f * u, 13f * u); lineTo(12f * u, 11.4f * u); lineTo(9f * u, 13f * u); close() }; drawCircle(color, 1.2f * u, p(12f, 16.6f)) }
        "month" -> { drawRoundRect(color, p(3.4f, 5f), Size(17.2f * u, 15.6f * u), androidx.compose.ui.geometry.CornerRadius(3f * u), line); seg(8f, 2.6f, 8f, 6.4f); seg(16f, 2.6f, 16f, 6.4f); crescent(11.8f, 13.4f, 3.8f) }
        "ADHAN" -> {
            path { moveTo(3f * u, 9.5f * u); lineTo(6.6f * u, 9.5f * u); lineTo(11.4f * u, 5f * u); lineTo(11.4f * u, 19f * u); lineTo(6.6f * u, 14.5f * u); lineTo(3f * u, 14.5f * u); close() }
            drawArc(color, -45f, 90f, false, p(10f, 8f), Size(6 * u, 8 * u), style = line)
            drawArc(color, -50f, 100f, false, p(10f, 4.6f), Size(11 * u, 14.8f * u), style = line)
        }
        "VIBRATE" -> {
            path { moveTo(9f * u, 5f * u); lineTo(15f * u, 5f * u); lineTo(15f * u, 19f * u); lineTo(9f * u, 19f * u); close() }
            seg(5.6f, 8f, 5.6f, 16f); seg(18.4f, 8f, 18.4f, 16f); seg(2.6f, 10f, 2.6f, 14f); seg(21.4f, 10f, 21.4f, 14f)
        }
        "NOTIFY", "SILENT" -> {
            path { moveTo(5f * u, 17f * u); cubicTo(7.4f * u, 14.6f * u, 5.4f * u, 5f * u, 12f * u, 5f * u); cubicTo(18.6f * u, 5f * u, 16.6f * u, 14.6f * u, 19f * u, 17f * u); close() }
            seg(12f, 3f, 12f, 4f); seg(10.4f, 20.4f, 13.6f, 20.4f)
            if (name == "SILENT") seg(4f, 3.6f, 20f, 21f)
        }
        "settings" -> { drawCircle(color, 6f * u, p(12f, 12f), style = line); drawCircle(color, 2.2f * u, p(12f, 12f), style = line); rays(12f, 12f, 7.4f, 9.6f, 0, 315) }
        "look" -> { drawCircle(color, 9.2f * u, p(12f, 12f), style = line); drawArc(color, 90f, 180f, true, p(5.6f, 5.6f), Size(12.8f * u, 12.8f * u)) }
        "update" -> { seg(12f, 3.6f, 12f, 14.6f); path { moveTo(7.4f * u, 10.2f * u); lineTo(12f * u, 14.8f * u); lineTo(16.6f * u, 10.2f * u) }; path { moveTo(4f * u, 15.6f * u); lineTo(4f * u, 18f * u); quadraticTo(4f * u, 20.4f * u, 6.4f * u, 20.4f * u); lineTo(17.6f * u, 20.4f * u); quadraticTo(20f * u, 20.4f * u, 20f * u, 18f * u); lineTo(20f * u, 15.6f * u) } }
        "globe" -> { drawCircle(color, 9.2f * u, p(12f, 12f), style = line); drawOval(color, p(8f, 2.8f), Size(8f * u, 18.4f * u), style = line); seg(2.8f, 12f, 21.2f, 12f) }
        "play" -> path(true) { moveTo(8f * u, 5f * u); lineTo(19f * u, 12f * u); lineTo(8f * u, 19f * u); close() }
        "stop" -> drawRoundRect(color, p(6.5f, 6.5f), Size(11 * u, 11 * u), androidx.compose.ui.geometry.CornerRadius(2f * u))
        "mark" -> path { moveTo(7f * u, 4f * u); lineTo(17f * u, 4f * u); lineTo(17f * u, 20f * u); lineTo(12f * u, 16f * u); lineTo(7f * u, 20f * u); close() }
    }
}
