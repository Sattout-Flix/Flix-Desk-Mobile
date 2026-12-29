package com.flix.deskmobile.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Alert
import com.flix.deskmobile.Sayings
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.prayer.Prayer
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.PI
import kotlin.math.cos

val PRAYER_STYLES = listOf("قائمة" to "List", "بطاقات" to "Cards", "مسار الشمس" to "Sun path")

private fun left(store: Store, to: ZonedDateTime, now: ZonedDateTime): String {
    val s = Duration.between(now, to).seconds.coerceAtLeast(0)
    return "%d:%02d:%02d".format(java.util.Locale.ENGLISH, s / 3600, s / 60 % 60, s % 60)
        .let { store.tr("بقي $it", "in $it") }
}

fun moonDay(store: Store): Int = HijrahDate.from(store.today().plusDays(store.int("hijri_shift", 0).toLong())).get(ChronoField.DAY_OF_MONTH)

/** A page whose picture runs under the status bar and scrolls away with the rest. What stands at its very top takes the given modifier, to be gone before it reaches the clock. */
@Composable
fun PicturePage(tall: androidx.compose.ui.unit.Dp, picture: @Composable (Modifier) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val g = LocalGlass.current
    val scroll: ScrollState = rememberScrollState()
    // [tall]: how far the picture still lies under the status bar.
    val limit = with(androidx.compose.ui.platform.LocalDensity.current) { tall.toPx() }
    val past by remember { derivedStateOf { scroll.value > limit } }
    StatusIcons(white = !past || g.dark)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            picture(Modifier.graphicsLayer { alpha = (1 - scroll.value / 40.dp.toPx()).coerceIn(0f, 1f) })
            Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
        if (past) Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to g.ground.copy(alpha = 0.94f), 0.6f to g.ground.copy(alpha = 0.85f), 1f to g.ground.copy(alpha = 0f))).statusBarsPadding().height(16.dp))
    }
}

/** White status bar icons over a sky, whatever the theme. */
@Composable
fun StatusIcons(white: Boolean) {
    val controller = (LocalView.current.context as? android.app.Activity)?.window?.insetsController
    val dark = LocalGlass.current.dark
    val flag = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
    LaunchedEffect(white, dark) { controller?.setSystemBarsAppearance(if (white) 0 else flag, flag) }
    DisposableEffect(dark) { onDispose { controller?.setSystemBarsAppearance(if (dark) 0 else flag, flag) } }
}

@Composable
private fun Pill(text: String, onClick: (() -> Unit)? = null, strong: Boolean = false) = Text(
    text,
    // The countdown can lie over the sun, so it brings its own dark.
    Modifier.clip(CircleShape).background(if (strong) Color(0xFF0B1B33).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.13f))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.1f))), CircleShape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = if (strong) 7.dp else 11.dp),
    color = Color.White, fontSize = if (strong) 19.sp else 15.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
)

/** The sky over the first page, with the next prayer in it. [onCity]: the city can be changed here. */
@Composable
fun NextHead(store: Store, version: Int, top: Modifier, onCity: (() -> Unit)? = null) {
    val g = LocalGlass.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val now = remember(tick, version) { store.now() }
    val (next, at) = remember(tick, version) { store.next() }
    val times = remember(version, now.toLocalDate()) { store.times(now.toLocalDate()) }
    val minute = now.toEpochSecond() / 60
    val sky = remember(minute, times) { skyAt(times, minute) }
    val light = remember(minute, times) { lightAt(times, minute) }
    Box(Modifier.fillMaxWidth().height(430.dp)) {
        SkyScene(sky, light, remember(version, now.toLocalDate()) { moonDay(store) }, g.ground, Modifier.fillMaxSize(), 0.8f)
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(top.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Pill(store.city.let { store.tr(it.ar, it.en) }, onCity)
                Text(store.hijri(), color = Color.White, fontSize = 16.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(store.tr("الصلاة القادمة", "Next prayer"), color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp)
            if (store.english) Text(store.name(next, at.toLocalDate()), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
            else Naskh(store.name(next, at.toLocalDate()), 52, color = Color.White)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(store.clock(at), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light)
                Pill(left(store, at, now), strong = true)
            }
        }
    }
}

@Composable
fun Home(store: Store, version: Int, go: (String) -> Unit) {
    val g = LocalGlass.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val now = remember(tick, version) { store.now() }
    val (next, at) = remember(tick, version) { store.next() }
    val city = store.city.let { store.tr(it.ar, it.en) }
    var choosing by remember { mutableStateOf(false) }
    if (choosing) CitySheet(store) { choosing = false }

    PicturePage(330.dp, { top -> NextHead(store, version, top) { choosing = true } }) {
        NotificationAsk(store)
        UpdateNote(store, version, go)
        Muted(store)
        if (!store.chosen) Card(lit = true, onClick = { choosing = true }) {
            Text(store.tr("اختر مدينتك لتكون الأوقات صحيحة ←", "Choose your city for correct times →"), fontSize = 18.sp)
            Soft(store.tr("الأوقات الآن لمدينة $city", "Showing times for $city"))
        }

        // After isha the list turns to the coming day.
        val day = at.toLocalDate()
        val shown = remember(version, day) { store.times(day) }
        if (day != now.toLocalDate()) Text(store.tr("مواقيت الغد", "Tomorrow"), color = g.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Times(store, store.int("home_style", 0), shown, now, next, go)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                Triple("adhan", "ADHAN", store.tr("الأذان", "Adhan")), Triple("qibla", "qibla", store.tr("القبلة", "Qibla")),
                Triple("tasbih", "beads", store.tr("السبحة", "Tasbih")), Triple("imsakiya", "lantern", store.tr("إمساكية", "Ramadan")),
            ).forEach { (page, icon, label) ->
                Column(
                    Modifier.weight(1f).glass(g, 22).clickable { go(page) }.padding(vertical = 14.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
                ) {
                    Glyph(icon, g.gold, 28.dp)
                    Text(label, fontSize = 14.sp, maxLines = 1)
                }
            }
        }

        val saying = remember(version) { Sayings.current(store) }
        Box(Modifier.fillMaxWidth().glass(g).girih(g.gold.copy(alpha = 0.16f))) {
            Column(Modifier.padding(18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Rule()
                if (saying.kind == "VERSE" && saying.arabic) Naskh(saying.text, 26, Modifier.fillMaxWidth(), align = TextAlign.Center, lines = 20)
                else Text(saying.text, Modifier.fillMaxWidth(), fontSize = 22.sp, lineHeight = 40.sp, textAlign = TextAlign.Center)
                Rule()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Soft(saying.who, Modifier.weight(1f))
                    Chip(store.tr("غيّرها ↻", "Another ↻"), false) { Alerts.newSaying(store.context, notify = false) }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun Times(store: Store, style: Int, times: List<ZonedDateTime>, now: ZonedDateTime, next: Prayer, go: (String) -> Unit) {
    var picked by remember { mutableStateOf<Prayer?>(null) }
    picked?.let { AlertSheet(store, it, go) { picked = null } }
    TimesIn(style, store, times, now, next) { picked = it }
}

@Composable
private fun TimesIn(style: Int, store: Store, times: List<ZonedDateTime>, now: ZonedDateTime, next: Prayer, onPick: (Prayer) -> Unit) = when (style) {
    1 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Prayer.entries.chunked(3).forEach { three ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                three.forEach { p -> TimeCard(store, p, times[p.ordinal], p == next, Modifier.weight(1f)) { onPick(p) } }
            }
        }
    }
    2 -> SunPath(store, times, now, next, onPick)
    else -> TimeList(store, times, now, next, onPick)
}

/** The prayer screen in small, for choosing its style. */
@Composable
fun HomePicture(store: Store, style: Int) {
    val g = LocalGlass.current
    val now = remember { store.now() }
    val today = remember { store.times() }
    val (next, at) = remember { store.next() }
    val minute = now.toEpochSecond() / 60
    Column(Modifier.fillMaxSize().background(g.ground)) {
        Box(Modifier.fillMaxWidth().height(270.dp)) {
            SkyScene(skyAt(today, minute), lightAt(today, minute), moonDay(store), g.ground, Modifier.fillMaxSize(), 0.9f)
            Text(store.clock(at), Modifier.align(Alignment.TopCenter).padding(top = 18.dp), color = Color.White, fontSize = 50.sp, fontWeight = FontWeight.Light)
        }
        Box(Modifier.padding(horizontal = 14.dp)) { TimesIn(style, store, remember { store.times(at.toLocalDate()) }, now, next) {} }
    }
}

/** What this prayer does; everything looks silent while the adhan is muted. */
@Composable
private fun AlertMark(store: Store, p: Prayer, color: Color, size: androidx.compose.ui.unit.Dp) {
    val alert = store.alert(p).let { if (it == Alert.ADHAN && store.bool("muted", false)) Alert.SILENT else it }
    Glyph(alert.name, if (alert == Alert.SILENT) color.copy(alpha = 0.7f) else color, size)
}

/** The choices by name; a stray tap must not silence a prayer. */
@Composable
private fun AlertSheet(store: Store, p: Prayer, go: (String) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    val g = LocalGlass.current
    val alert = store.alert(p)
    Text(store.tr("تنبيه ", "Alert for ") + store.label(p), fontSize = 20.sp, fontWeight = FontWeight.Bold)
    (if (p == Prayer.SUNRISE) Alert.entries - Alert.ADHAN else Alert.entries).forEach { a ->
        Card(lit = a == alert, onClick = { store.set("alert_${p.name}", a.name); onClose() }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(a.name, g.gold, 26.dp)
                Spacer(Modifier.width(14.dp))
                Column { Text(alertName(store, a), fontSize = 19.sp); Soft(alertNote(store, a)) }
            }
        }
    }
    Chip(store.tr("الصوت وقوته وتعديل الوقت ←", "Voice, loudness, time →"), false) { onClose(); go("adhan_${p.name}") }
}

@Composable
private fun TimeList(store: Store, times: List<ZonedDateTime>, now: ZonedDateTime, next: Prayer, onPick: (Prayer) -> Unit) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxWidth().glass(g, 30).padding(8.dp)) {
        Prayer.entries.forEach { p ->
            val on = p == next
            // Past ones step back, but what they do next time does not.
            val dim = Modifier.alpha(if (!on && times[p.ordinal].isBefore(now)) 0.7f else 1f)
            Row(
                Modifier.fillMaxWidth().then(if (on) Modifier.glass(g, 22, lit = true) else Modifier.clip(RoundedCornerShape(22.dp))).clickable { onPick(p) }
                    .heightIn(min = 52.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(dim) { Glyph(p.name, if (on) g.accentText else g.gold, 26.dp) }
                Spacer(Modifier.width(14.dp))
                Text(store.name(p, times[0].toLocalDate()), dim.weight(1f), fontSize = 20.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                Text(store.clock(times[p.ordinal]), dim, fontSize = 22.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                Spacer(Modifier.width(18.dp))
                AlertMark(store, p, g.gold, 22.dp)
            }
        }
    }
}

@Composable
private fun TimeCard(store: Store, p: Prayer, at: ZonedDateTime, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val g = LocalGlass.current
    val sky = skyOf(p)
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.clip(shape).background(Brush.verticalGradient(listOf(sky.top, lerp(sky.mid, Color.Black, 0.20f), lerp(sky.low, Color.Black, 0.38f))))
            .border(if (on) 2.dp else 1.dp, if (on) g.accent else Color.White.copy(alpha = 0.25f), shape).clickable(onClick = onClick).padding(vertical = 14.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        Glyph(p.name, Color.White, 28.dp)
        Text(store.name(p, at.toLocalDate()), color = Color.White, fontSize = 17.sp)
        Text(store.clock(at, false), color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        AlertMark(store, p, Color.White, 18.dp)
    }
}

/** The day as the sun's own curve, with each prayer standing where it falls. */
@Composable
private fun SunPath(store: Store, times: List<ZonedDateTime>, now: ZonedDateTime, next: Prayer, onPick: (Prayer) -> Unit) {
    val g = LocalGlass.current
    val start = times[0].toLocalDate().atStartOfDay(times[0].zone)
    fun share(t: ZonedDateTime) = Duration.between(start, t).seconds / 86400f
    val noon = share(times[2])
    fun height(x: Float) = cos(2 * PI * (x - noon)).toFloat()
    Column(Modifier.fillMaxWidth().glass(g, 30).padding(14.dp)) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            fun point(x: Float) = Offset(size.width * (if (store.english) x else 1 - x), size.height * (0.5f - 0.42f * height(x)))
            val horizon = point(share(times[1])).y
            val curve = Path().apply { for (k in 0..96) point(k / 96f).let { if (k == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            drawLine(g.text.copy(alpha = 0.25f), Offset(0f, horizon), Offset(size.width, horizon), 1.dp.toPx())
            drawPath(curve, Brush.verticalGradient(listOf(g.gold, g.text.copy(alpha = 0.2f))), style = Stroke(2.5.dp.toPx()))
            Prayer.entries.forEach { p ->
                val c = point(share(times[p.ordinal]))
                drawCircle(g.ground, 7.dp.toPx(), c)
                drawCircle(if (p == next) g.accent else g.gold, 5.dp.toPx(), c)
            }
            val here = point(((share(now) % 1f) + 1f) % 1f)
            drawCircle(Brush.radialGradient(listOf(g.accent.copy(alpha = 0.7f), Color.Transparent), here, 24.dp.toPx()), 24.dp.toPx(), here)
            drawCircle(Color.White, 6.dp.toPx(), here)
        }
        Spacer(Modifier.height(10.dp))
        Row {
            Prayer.entries.forEach { p ->
                Column(Modifier.weight(1f).then(if (p == next) Modifier.glass(g, 16, lit = true) else Modifier.clip(RoundedCornerShape(16.dp))).clickable { onPick(p) }.padding(vertical = 8.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                    Glyph(p.name, if (p == next) g.accentText else g.gold, 20.dp)
                    Text(store.name(p, times[0].toLocalDate()), fontSize = 13.sp, maxLines = 1)
                    Text(store.clock(times[p.ordinal], false), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    AlertMark(store, p, g.gold, 16.dp)
                }
            }
        }
    }
}
