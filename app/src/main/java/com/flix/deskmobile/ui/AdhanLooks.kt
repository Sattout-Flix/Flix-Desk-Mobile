package com.flix.deskmobile.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Store
import com.flix.deskmobile.prayer.Prayer
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What fills the screen during the adhan. Every one of them tells the time of its prayer: by its sky, and by where the sun, the hand or the lit lantern stands. */
val ADHAN_LOOKS = listOf("سماء ومسجد" to "Sky and mosque", "محراب" to "Mihrab", "مسار الشمس" to "Sun path", "دائرة اليوم" to "Ring of the day", "فوانيس" to "Lanterns")

/** This prayer's own look, or else the one for all. */
fun adhanLook(s: Store, p: Prayer?) = (if (p == null) -1 else s.int("adhan_look_${p.name}", -1)).let { if (it in ADHAN_LOOKS.indices) it else s.int("adhan_look", 0).coerceIn(ADHAN_LOOKS.indices) }

private val GOLD = Color(0xFFE3C27A)
private val NIGHT_GROUND = Color(0xFF070912)

private fun lightOf(p: Prayer) = Light(p in listOf(Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR), when (p) { Prayer.SUNRISE -> 0.06f; Prayer.DHUHR -> 0.5f; Prayer.MAGHRIB -> 0.2f; else -> 0.74f })
/** At noon the sun stands clear above the dome. */
private fun arcOf(p: Prayer) = if (p == Prayer.DHUHR) 205f else 150f

/** [small]: a picture for choosing, without the phone's bars and standing still. */
@Composable
fun AdhanFace(store: Store, prayer: Prayer, look: Int, sounding: Boolean, small: Boolean = false, onStop: () -> Unit) {
    // Reads only while drawing, so nothing is laid out again for it.
    val breath: State<Float> = if (sounding && !small) rememberInfiniteTransition(label = "breath").animateFloat(0.55f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath") else remember { mutableFloatStateOf(0.8f) }
    val sky = skyOf(prayer)
    val times = remember(prayer) { store.times() }
    val bars = if (small) Modifier.padding(top = 26.dp) else Modifier.statusBarsPadding()
    when (look) {
        1 -> Mihrab(store, prayer, sky, breath, bars, sounding, small, onStop)
        2 -> Course(store, prayer, sky, times, breath, sounding, small, onStop)
        3 -> DayRing(store, prayer, sky, times, breath, bars, sounding, small, onStop)
        4 -> Lanterns(store, prayer, sky, breath, sounding, small, onStop)
        else -> Column(Modifier.fillMaxSize().background(NIGHT_GROUND)) {
            // The words below stand on the ground, and the sky takes what room they leave.
            Box(Modifier.fillMaxWidth().weight(1f)) {
                SkyScene(sky, lightOf(prayer), moonDay(store), NIGHT_GROUND, Modifier.fillMaxSize(), 0.94f, arc = arcOf(prayer))
                Words(store, prayer, Modifier.fillMaxWidth().then(bars).padding(top = 44.dp))
            }
            Foot(store, sounding, small, Modifier.background(NIGHT_GROUND).girih(GOLD.copy(alpha = 0.10f)), onStop)
        }
    }
}

@Composable
private fun Words(store: Store, prayer: Prayer, modifier: Modifier = Modifier, name: Int = 86, lead: Boolean = true) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    if (lead) Text(store.tr("حان الآن وقت صلاة", "It is time for"), color = Color.White.copy(alpha = 0.9f), fontSize = 21.sp)
    if (store.english) Text(store.name(prayer), color = Color.White, fontSize = (name * 0.72f).sp, fontWeight = FontWeight.Bold, maxLines = 1) else Naskh(store.name(prayer), name, color = Color.White)
    Text(store.clock(store.times()[prayer.ordinal]), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
    Text(store.city.let { store.tr(it.ar, it.en) }, color = Color.White.copy(alpha = 0.8f), fontSize = 17.sp)
}

/** The dua and the button, the same under every picture. */
@Composable
private fun Foot(store: Store, sounding: Boolean, small: Boolean, modifier: Modifier = Modifier, onStop: () -> Unit) {
    Column(Modifier.fillMaxWidth().then(modifier).then(if (small) Modifier else Modifier.navigationBarsPadding()).padding(start = 24.dp, end = 24.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Rule(color = GOLD)
        Text(
            "اللهم ربّ هذه الدعوة التامة، والصلاة القائمة، آتِ محمدًا الوسيلة والفضيلة، وابعثه مقامًا محمودًا الذي وعدته",
            Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Color.White, fontSize = 18.sp, lineHeight = 31.sp, textAlign = TextAlign.Center,
            style = TextStyle(lineBreak = LineBreak.Heading),
        )
        Text(store.tr("الدعاء بعد الأذان · رواه البخاري", "The dua after the adhan · al-Bukhari"), color = GOLD, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        Text(
            if (sounding) store.tr("إيقاف الأذان", "Stop the adhan") else store.tr("إغلاق", "Close"),
            Modifier.fillMaxWidth().glass(Glass(LocalGlass.current.accent, true), 30, lit = sounding).clickable(onClick = onStop).padding(vertical = 17.dp),
            color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
    }
}

// ---------- Mihrab: the sky seen through an arch ----------

private fun arch(w: Float, h: Float, inset: Float = 0f) = Path().apply {
    val head = w * 0.60f
    val l = inset; val r = w - inset; val top = inset * 1.5f; val spring = top + head
    moveTo(l, h); lineTo(l, spring)
    cubicTo(l, top + head * 0.40f, w * 0.34f, top + head * 0.27f, w / 2, top)
    cubicTo(w * 0.66f, top + head * 0.27f, r, top + head * 0.40f, r, spring)
    lineTo(r, h); close()
}

@Composable
private fun Mihrab(store: Store, prayer: Prayer, sky: Sky, breath: State<Float>, bars: Modifier, sounding: Boolean, small: Boolean, onStop: () -> Unit) {
    val wall = lerp(sky.top, Color.Black, 0.45f)
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(wall, lerp(wall, Color.Black, 0.55f)))).girih(GOLD.copy(alpha = 0.13f), 58.dp, fade = false)) {
        Box(Modifier.fillMaxWidth().weight(1f).then(bars).padding(start = 30.dp, end = 30.dp, top = 22.dp)) {
            // Its light falls on the wall around it.
            Canvas(Modifier.fillMaxSize()) { drawCircle(Brush.radialGradient(listOf(sky.low.copy(alpha = 0.5f * breath.value), Color.Transparent), center, size.maxDimension * 0.62f), size.maxDimension * 0.62f) }
            Box(Modifier.fillMaxSize().padding(10.dp).clip(GenericShape { s, _ -> addPath(arch(s.width, s.height)) })) {
                SkyScene(sky, lightOf(prayer), moonDay(store), lerp(wall, Color.Black, 0.55f), Modifier.fillMaxSize(), 0.86f, arc = arcOf(prayer))
                Words(store, prayer, Modifier.fillMaxWidth().padding(top = 108.dp), 66, lead = false)
            }
            Canvas(Modifier.fillMaxSize()) {
                drawPath(arch(size.width, size.height), Brush.verticalGradient(listOf(GOLD, GOLD.copy(alpha = 0.25f))), style = Stroke(1.2.dp.toPx()))
                drawPath(arch(size.width, size.height, 10.dp.toPx()), Brush.verticalGradient(listOf(Color(0xFFFFE9B8), GOLD.copy(alpha = 0.5f))), style = Stroke(3.dp.toPx()))
                drawPath(starPath(Offset(size.width / 2, -4.dp.toPx()), 9.dp.toPx()), GOLD)
            }
        }
        Foot(store, sounding, small, Modifier.padding(top = 10.dp), onStop)
    }
}

// ---------- Sun path: where the sun stands on its way ----------

@Composable
private fun Course(store: Store, prayer: Prayer, sky: Sky, times: List<ZonedDateTime>, breath: State<Float>, sounding: Boolean, small: Boolean, onStop: () -> Unit) {
    val start = times[0].toLocalDate().atStartOfDay(times[0].zone).toEpochSecond()
    fun share(p: Prayer) = (times[p.ordinal].toEpochSecond() - start) / 86400f
    val noon = share(Prayer.DHUHR)
    val rise = cos(2 * PI * (share(Prayer.SUNRISE) - noon)).toFloat()
    val day = prayer in listOf(Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR)
    val ground = lerp(sky.top, Color.Black, 0.62f)
    val moonAge = moonDay(store)
    Column(Modifier.fillMaxSize().background(ground)) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val mid = size.height * 0.64f
            val high = size.height * 0.44f
            fun at(x: Float) = Offset(size.width * (if (store.english) x else 1 - x), mid - high * cos(2 * PI * (x - noon)).toFloat() * 0.82f)
            val horizon = mid - high * rise * 0.82f
            drawRect(Brush.verticalGradient(0f to sky.top, 0.6f to sky.mid, 1f to sky.low, endY = horizon), size = Size(size.width, horizon))
            drawRect(Brush.verticalGradient(listOf(lerp(sky.low, ground, 0.55f), ground), horizon, size.height), Offset(0f, horizon), Size(size.width, size.height - horizon))
            val curve = Path().apply { for (k in 0..120) at(k / 120f).let { if (k == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            drawPath(curve, Color.White.copy(alpha = 0.35f), style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx())), cap = StrokeCap.Round))
            drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, horizon), Offset(size.width, horizon), 1.dp.toPx())
            Prayer.entries.forEach { p -> if (p != prayer) drawCircle(Color.White.copy(alpha = if (p.ordinal < prayer.ordinal) 0.95f else 0.45f), 4.5.dp.toPx(), at(share(p))) }
            val here = at(share(prayer))
            orb(here, 21.dp.toPx(), day, moonAge, breath.value)
        }
        Words(store, prayer, Modifier.fillMaxWidth().offset(y = (-6).dp), 72)
        Spacer(Modifier.height(10.dp))
        Foot(store, sounding, small, onStop = onStop)
    }
}

private fun DrawScope.orb(c: Offset, r: Float, sun: Boolean, moonAge: Int, breath: Float) {
    val shine = if (sun) Color(0xFFFFE3A0) else Color(0xFFDDE6FF)
    drawCircle(Brush.radialGradient(listOf(shine.copy(alpha = 0.75f * breath), Color.Transparent), c, r * 4.4f), r * 4.4f, c)
    if (sun) drawCircle(Color(0xFFFFF4D6), r, c)
    else { drawCircle(Color(0xFF1A2348).copy(alpha = 0.85f), r, c); drawPath(moon(c, r * 0.94f, moonAge), Color(0xFFFFF6DF)) }
}

// ---------- Ring: twenty-four hours, noon above and midnight below ----------

@Composable
private fun DayRing(store: Store, prayer: Prayer, sky: Sky, times: List<ZonedDateTime>, breath: State<Float>, bars: Modifier, sounding: Boolean, small: Boolean, onStop: () -> Unit) {
    val start = times[0].toLocalDate().atStartOfDay(times[0].zone).toEpochSecond() / 60
    val noon = times[2].toEpochSecond() / 60 - start
    val hours = remember(times) { List(97) { k -> skyAt(times, start + (noon + 360 + k * 15) % 1440).let { lerp(it.mid, it.low, 0.55f) } } }
    val moonAge = moonDay(store)
    val day = prayer in listOf(Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR)
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(sky.top, lerp(sky.mid, Color.Black, 0.35f), lerp(sky.top, Color.Black, 0.7f)))).girih(Color.White.copy(alpha = 0.07f), 58.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f).then(bars).padding(16.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2 - 20.dp.toPx()
                val thick = 20.dp.toPx()
                fun at(minute: Long, radius: Float): Offset { val a = 2 * PI * (minute - noon) / 1440 - PI / 2; return center + Offset((cos(a) * radius).toFloat(), (sin(a) * radius).toFloat()) }
                drawCircle(Brush.radialGradient(listOf(sky.low.copy(alpha = 0.32f * breath.value), Color.Transparent), center, r * 1.35f), r * 1.35f)
                drawCircle(Color.Black.copy(alpha = 0.22f), r)
                // The sweep starts at three o'clock, a quarter of the day after noon.
                drawCircle(Brush.sweepGradient(hours, center), r, style = Stroke(thick))
                drawCircle(Color.White.copy(alpha = 0.35f), r + thick / 2, style = Stroke(1.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.35f), r - thick / 2, style = Stroke(1.dp.toPx()))
                for (h in 0 until 24) drawLine(Color.White.copy(alpha = if (h % 6 == 0) 0.7f else 0.28f), at(h * 60L, r - thick), at(h * 60L, r - thick - (if (h % 6 == 0) 9 else 5).dp.toPx()), 1.4.dp.toPx(), StrokeCap.Round)
                Prayer.entries.forEach { p -> if (p != prayer) drawCircle(Color.White, 4.dp.toPx(), at(times[p.ordinal].toEpochSecond() / 60 - start, r)) }
                orb(at(times[prayer.ordinal].toEpochSecond() / 60 - start, r), 17.dp.toPx(), day, moonAge, breath.value)
            }
            Words(store, prayer, name = 62)
        }
        Foot(store, sounding, small, onStop = onStop)
    }
}

// ---------- Lanterns: one for each prayer, lit one after the other through the day ----------

@Composable
private fun Lanterns(store: Store, prayer: Prayer, sky: Sky, breath: State<Float>, sounding: Boolean, small: Boolean, onStop: () -> Unit) {
    val five = Prayer.entries - Prayer.SUNRISE
    val now = five.indexOf(prayer).coerceAtLeast(0)
    val ground = lerp(sky.top, Color.Black, 0.72f)
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(sky.top, sky.mid, lerp(sky.low, sky.mid, 0.35f), ground, ground)))) {
        Spacer(Modifier.fillMaxWidth().weight(1f).drawWithCache {
            val random = java.util.Random(11)
            val stars = List(60) { Triple(Offset(random.nextFloat() * size.width, random.nextFloat() * size.height), 0.4f + random.nextFloat() * 0.8f, 0.25f + random.nextFloat() * 0.6f) }
            val drops = listOf(0.50f, 0.36f, 0.58f, 0.34f, 0.48f)
            onDrawBehind {
                if (sky.stars > 0f) stars.forEach { (at, r, a) -> drawCircle(Color.White.copy(alpha = a * sky.stars), r.dp.toPx(), at) }
                // The lit one last, its light lies over its neighbours.
                (five.indices - now + now).forEach { i ->
                    val x = size.width * (0.12f + 0.19f * i).let { if (store.english) it else 1 - it }
                    lantern(Offset(x, size.height * if (i == now) 0.62f else drops[i]), (if (i == now) 42 else 24).dp, if (i == now) 1f else if (i < now) 0.42f else 0f, if (i == now) breath.value else 0.8f)
                }
            }
        })
        Words(store, prayer, Modifier.fillMaxWidth(), 76)
        Spacer(Modifier.height(10.dp))
        Foot(store, sounding, small, onStop = onStop)
    }
}

/** Hangs from the upper edge; [c] is the middle of its glass, [half] half its width. */
private fun DrawScope.lantern(c: Offset, half: Dp, lit: Float, breath: Float) {
    val w = half.toPx()
    val flame = Color(0xFFFFC765)
    val metal = if (lit > 0f) lerp(Color(0xFF8A6A2C), GOLD, lit) else Color.White.copy(alpha = 0.45f)
    val line = Stroke(w * 0.07f, join = StrokeJoin.Round, cap = StrokeCap.Round)
    fun poly(vararg p: Float) = Path().apply { for (k in p.indices step 2) if (k == 0) moveTo(c.x + p[0] * w, c.y + p[1] * w) else lineTo(c.x + p[k] * w, c.y + p[k + 1] * w); close() }
    if (lit > 0f) drawCircle(Brush.radialGradient(listOf(flame.copy(alpha = 0.62f * lit * breath), Color.Transparent), c, w * 3.6f), w * 3.6f, c)
    drawLine(metal, Offset(c.x, 0f), Offset(c.x, c.y - w * 2.02f), w * 0.05f)
    drawCircle(metal, w * 0.15f, Offset(c.x, c.y - w * 1.88f), style = line)
    val body = poly(-0.62f, -0.9f, 0.62f, -0.9f, 0.96f, 0f, 0.62f, 1.0f, -0.62f, 1.0f, -0.96f, 0f)
    if (lit > 0f) drawPath(body, Brush.radialGradient(listOf(Color(0xFFFFF3CF).copy(alpha = 0.35f + 0.65f * lit), flame.copy(alpha = 0.55f * lit + 0.15f)), c, w * 1.25f)) else drawPath(body, Color.Black.copy(alpha = 0.22f))
    drawPath(body, metal, style = line)
    // The panes, and the star cut into the middle one.
    drawPath(poly(-0.3f, -0.9f, 0.3f, -0.9f, 0.42f, 0f, 0.3f, 1.0f, -0.3f, 1.0f, -0.42f, 0f), metal.copy(alpha = metal.alpha * 0.7f), style = Stroke(w * 0.045f))
    drawPath(starPath(c, w * 0.26f), metal, style = Stroke(w * 0.05f))
    drawPath(Path().apply { moveTo(c.x - w * 0.74f, c.y - w * 0.9f); cubicTo(c.x - w * 0.6f, c.y - w * 1.4f, c.x - w * 0.16f, c.y - w * 1.3f, c.x, c.y - w * 1.74f); cubicTo(c.x + w * 0.16f, c.y - w * 1.3f, c.x + w * 0.6f, c.y - w * 1.4f, c.x + w * 0.74f, c.y - w * 0.9f); close() }, metal)
    drawRoundRect(metal, Offset(c.x - w * 0.74f, c.y + w * 0.98f), Size(w * 1.48f, w * 0.2f), androidx.compose.ui.geometry.CornerRadius(w * 0.06f))
    drawPath(poly(-0.44f, 1.18f, 0.44f, 1.18f, 0.16f, 1.46f, -0.16f, 1.46f), metal)
}
