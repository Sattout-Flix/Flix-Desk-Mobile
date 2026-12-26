package com.flix.deskmobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.flix.deskmobile.Store
import com.flix.deskmobile.notch.*
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ---------- Small pictures of the weather ----------

private val SUNNY = Color(0xFFF7B733)
private val DROP = Color(0xFF3FA9F0)

private fun cloud(at: Offset, w: Float) = Path().apply {
    fun ball(x: Float, y: Float, r: Float) = addOval(androidx.compose.ui.geometry.Rect(at + Offset(x * w, y * w), r * w))
    ball(-0.27f, 0.06f, 0.17f); ball(-0.06f, -0.08f, 0.24f); ball(0.19f, 0.0f, 0.19f); ball(0.33f, 0.09f, 0.14f)
    addRoundRect(androidx.compose.ui.geometry.RoundRect(at.x - 0.44f * w, at.y + 0.02f * w, at.x + 0.47f * w, at.y + 0.23f * w, CornerRadius(0.105f * w)))
}

private fun DrawScope.sun(at: Offset, r: Float, rays: Boolean = true) {
    drawCircle(SUNNY, r, at)
    if (rays) for (k in 0 until 8) { val a = k * PI.toFloat() / 4; val d = Offset(cos(a), sin(a)); drawLine(SUNNY, at + d * (r * 1.42f), at + d * (r * 1.86f), r * 0.30f, StrokeCap.Round) }
}

private fun DrawScope.moon(at: Offset, r: Float, colour: Color) {
    val whole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(at, r)) }
    val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(at + Offset(r * 0.52f, -r * 0.34f), r * 0.86f)) }
    drawPath(Path().apply { op(whole, bite, PathOperation.Difference) }, colour)
}

private fun DrawScope.bolt(at: Offset, h: Float) = drawPath(Path().apply {
    moveTo(at.x + 0.10f * h, at.y); lineTo(at.x - 0.28f * h, at.y + 0.56f * h); lineTo(at.x - 0.02f * h, at.y + 0.56f * h); lineTo(at.x - 0.12f * h, at.y + h); lineTo(at.x + 0.30f * h, at.y + 0.38f * h); lineTo(at.x + 0.04f * h, at.y + 0.38f * h); close()
}, SUNNY)

@Composable
fun Sign(sky: SkyKind, size: Dp) {
    val g = LocalGlass.current
    val grey = if (g.dark) Color(0xFFD3DBE8) else Color(0xFF8595AD)
    val night = if (g.dark) Color(0xFFF1E2B4) else Color(0xFF6A63A8)
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        fun at(x: Float, y: Float) = Offset(x * s, y * s)
        when (sky) {
            SkyKind.SUN -> sun(center, s * 0.22f)
            SkyKind.MOON -> moon(center, s * 0.32f, night)
            SkyKind.PARTLY -> { sun(at(0.62f, 0.34f), s * 0.165f); drawPath(cloud(at(0.44f, 0.62f), s * 0.80f), grey) }
            SkyKind.VEILED -> { moon(at(0.64f, 0.34f), s * 0.23f, night); drawPath(cloud(at(0.44f, 0.62f), s * 0.80f), grey) }
            SkyKind.CLOUD -> { drawPath(cloud(at(0.62f, 0.40f), s * 0.60f), grey.copy(alpha = 0.55f)); drawPath(cloud(at(0.46f, 0.58f), s * 0.86f), grey) }
            SkyKind.FOG -> for ((k, w) in listOf(0.56f, 0.80f, 0.68f, 0.44f).withIndex()) { val y = 0.26f + k * 0.17f; drawLine(grey, at(0.5f - w / 2, y), at(0.5f + w / 2, y), s * 0.085f, StrokeCap.Round) }
            else -> {
                drawPath(cloud(at(0.49f, 0.40f), s * 0.88f), grey)
                when (sky) {
                    SkyKind.RAIN -> for (x in listOf(0.30f, 0.52f, 0.74f)) drawLine(DROP, at(x, 0.72f), at(x - 0.07f, 0.90f), s * 0.075f, StrokeCap.Round)
                    SkyKind.SNOW -> for ((x, y) in listOf(0.28f to 0.76f, 0.50f to 0.88f, 0.72f to 0.76f)) drawCircle(if (g.dark) Color.White else DROP, s * 0.055f, at(x, y))
                    else -> bolt(at(0.50f, 0.52f), s * 0.44f)
                }
            }
        }
    }
}

/** The sky as it is now, standing still, so that it costs nothing. */
private fun DrawScope.scene(w: Weather, left: Boolean) {
    val colours = when (w.sky) {
        SkyKind.SUN -> 0xFF1F69C4 to 0xFF7DBDF0
        SkyKind.MOON -> 0xFF0A1233 to 0xFF2C3C7C
        SkyKind.PARTLY -> 0xFF2A69B0 to 0xFF8DB9DD
        SkyKind.VEILED -> 0xFF10183A to 0xFF37477A
        SkyKind.CLOUD, SkyKind.FOG -> if (w.day) 0xFF4A5D74 to 0xFF8FA2B5 else 0xFF161D2D to 0xFF3B465C
        SkyKind.RAIN -> if (w.day) 0xFF2A3D57 to 0xFF5B7A98 else 0xFF111A2B to 0xFF2E4260
        SkyKind.SNOW -> if (w.day) 0xFF43658F to 0xFF9DB9D4 else 0xFF17233C to 0xFF44597C
        SkyKind.STORM -> 0xFF171A30 to 0xFF494169
    }
    drawRect(Brush.verticalGradient(listOf(Color(colours.first), Color(colours.second))))
    // The picture stands on the side where there are no words.
    fun at(x: Float, y: Float) = Offset(if (left) size.width * x else size.width * (1 - x), size.height * y)
    val h = size.height
    val chance = Random(7)
    if (!w.day && w.sky in listOf(SkyKind.MOON, SkyKind.VEILED)) repeat(34) { drawCircle(Color.White.copy(alpha = 0.25f + chance.nextFloat() * 0.55f), (0.5f + chance.nextFloat() * 0.8f).dp.toPx(), Offset(chance.nextFloat() * size.width, chance.nextFloat() * h * 0.8f)) }
    fun light(c: Offset, r: Float, colour: Color) = drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = 0.55f), colour.copy(alpha = 0f)), c, r), r, c)
    val white = Color.White.copy(alpha = if (w.day) 0.92f else 0.55f)
    when (w.sky) {
        SkyKind.SUN -> { val c = at(0.17f, 0.38f); light(c, h * 0.80f, Color(0xFFFFE9A8)); drawCircle(Color(0xFFFFD65C), h * 0.21f, c) }
        SkyKind.MOON -> { val c = at(0.17f, 0.38f); light(c, h * 0.62f, Color(0xFFBFCBFF)); moon(c, h * 0.21f, Color(0xFFF6EBC6)) }
        SkyKind.PARTLY -> { val c = at(0.20f, 0.28f); light(c, h * 0.66f, Color(0xFFFFE9A8)); drawCircle(Color(0xFFFFD65C), h * 0.16f, c); drawPath(cloud(at(0.14f, 0.50f), h * 0.66f), white) }
        SkyKind.VEILED -> { val c = at(0.20f, 0.28f); light(c, h * 0.50f, Color(0xFFBFCBFF)); moon(c, h * 0.16f, Color(0xFFF6EBC6)); drawPath(cloud(at(0.14f, 0.50f), h * 0.66f), white) }
        SkyKind.FOG -> { drawPath(cloud(at(0.15f, 0.30f), h * 0.62f), white.copy(alpha = 0.5f)); for (k in 0..3) drawLine(Color.White.copy(alpha = 0.34f - k * 0.04f), at(0.03f + k % 2 * 0.04f, 0.36f + k * 0.11f), at(0.32f - k % 3 * 0.05f, 0.36f + k * 0.11f), 5.dp.toPx(), StrokeCap.Round) }
        else -> {
            drawPath(cloud(at(0.24f, 0.24f), h * 0.46f), white.copy(alpha = white.alpha * 0.45f))
            drawPath(cloud(at(0.15f, 0.38f), h * 0.70f), white.copy(alpha = white.alpha * if (w.sky == SkyKind.CLOUD || w.sky == SkyKind.SNOW) 0.95f else 0.72f))
            if (w.sky == SkyKind.STORM) bolt(at(0.15f, 0.47f), h * 0.28f)
            if (w.sky == SkyKind.RAIN || w.sky == SkyKind.STORM) repeat(46) {
                val p = Offset(chance.nextFloat() * size.width, chance.nextFloat() * h * 1.1f - h * 0.05f); val long = (7 + chance.nextFloat() * 8).dp.toPx()
                drawLine(Color.White.copy(alpha = 0.12f + chance.nextFloat() * 0.22f), p, p + Offset(-long * 0.30f, long), 1.2.dp.toPx(), StrokeCap.Round)
            }
            if (w.sky == SkyKind.SNOW) repeat(46) { drawCircle(Color.White.copy(alpha = 0.35f + chance.nextFloat() * 0.5f), (0.9f + chance.nextFloat() * 1.5f).dp.toPx(), Offset(chance.nextFloat() * size.width, chance.nextFloat() * h)) }
        }
    }
    // Shades behind the words, or white would drown in a bright sky.
    val shade = Color(0xFF0B1B33)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, shade.copy(alpha = 0.46f)).let { if (left) it else it.reversed() }))
    drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to shade.copy(alpha = 0.50f)))
}

// ---------- Its page ----------

/** Letters that keep their size, for cells that cannot grow. */
@Composable
private fun Cell(text: String, size: Dp, colour: Color, bold: Boolean = false) =
    Text(text, color = colour, fontSize = with(LocalDensity.current) { size.toSp() }, lineHeight = with(LocalDensity.current) { (size * 1.35f).toSp() }, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false)

@Composable
fun WeatherPage(store: Store, onOpen: (String) -> Unit) {
    settingsVersion(store)
    val g = LocalGlass.current
    val asking by Forecast.asking.collectAsState()
    LaunchedEffect(Unit) { Forecast.look(store) }
    if (!store.chosen) return Quiet("sky", store.tr("اختار مدينتك أول", "Choose your city first"), store.tr("وبيطلع هون الطقس فيها.", "Then its weather shows up here."), store.tr("اختار المدينة", "Choose a city")) { onOpen("settings") }
    if (!Forecast.on(store)) return Quiet("sky", store.tr("الطقس بدو إنترنت", "The weather needs the internet"),
        store.tr("بيجي من Open-Meteo، وبينبعت لهم مكان ${Forecast.city(store).ar} بالتقريب، مو موقعك.", "It comes from Open-Meteo. They are told roughly where ${Forecast.city(store).en} is, not where you are."), store.tr("شغّل الطقس", "Turn it on")) { Forecast.turn(store, true) }
    val w = Forecast.now(store) ?: return if (asking) Quiet("sky", store.tr("لحظة…", "One moment…"), store.tr("عم جيب الطقس", "Fetching the weather"))
        else Quiet("sky", store.tr("ما قدرت جيب الطقس", "Couldn’t get the weather"), store.tr("شوف الإنترنت. وبجرّب لحالي كمان شوي.", "Check the internet. It tries again by itself."), store.tr("جرّب هلق", "Try now")) { Forecast.look(store, true) }

    val here = LocalDateTime.now(w.zone)
    val city = Forecast.city(store).let { store.tr(it.ar, it.en) }
    val hours = w.hours.filter { it.time.isAfter(here) }.take(6)
    val days = w.days.filter { !it.date.isBefore(here.toLocalDate()) }.take(6)
    fun name(s: SkyKind) = store.tr(s.ar, s.en)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        val facts = listOf(store.tr("المحسوسة ", "Feels like ") + degrees(store, w.feels), store.tr("رطوبة ", "Humidity ") + "${w.humid}%", store.tr("رياح ", "Wind ") + wind(store, w.wind))
        val words = "$city، ${degrees(store, w.degrees)}، ${name(w.sky)}. ${facts.joinToString("، ")}"
        Box(Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(20.dp)).drawBehind { scene(w, !store.english) }.clearAndSetSemantics { contentDescription = words }) {
            Row(Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Cell(degrees(store, w.degrees), 52.dp, Color.White, true)
                Column { Cell(name(w.sky), 19.dp, Color.White, true); Cell(city, 15.dp, Color.White.copy(alpha = 0.92f)) }
            }
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 18.dp, vertical = 11.dp), Arrangement.SpaceBetween) { facts.forEach { Cell(it, 14.dp, Color.White) } }
        }
        if (hours.isNotEmpty()) Row(Modifier.fillMaxWidth()) {
            hours.forEach { h ->
                val at = store.clock(h.time.atZone(w.zone), false)
                Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$at، ${degrees(store, h.degrees)}، ${name(h.sky)}" + if (h.rain >= 20) store.tr("، احتمال المطر ${h.rain}%", ", ${h.rain}% chance of rain") else "" }, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
                    Cell(at, 13.dp, g.soft)
                    Sign(h.sky, 26.dp)
                    Cell(degrees(store, h.degrees), 15.dp, g.text, true)
                    // The line stays even when it is empty, so that the row keeps its height.
                    Cell(if (h.rain >= 20) "${h.rain}%" else " ", 12.dp, if (g.dark) Color(0xFF7CC4F8) else Color(0xFF1668A8), true)
                }
            }
        }
        if (days.isNotEmpty()) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(g.text.copy(alpha = 0.06f)).padding(vertical = 8.dp)) {
            days.forEach { d ->
                val day = if (d.date == here.toLocalDate()) store.tr("اليوم", "Today") else store.part(if (store.english) "EEE" else "EEEE", d.date).removePrefix("ال")
                Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$day، ${name(d.sky)}، ${degrees(store, d.high)}، ${degrees(store, d.low)}" }, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
                    Cell(day, 13.dp, g.soft)
                    Sign(d.sky, 24.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Cell(degrees(store, d.high), 14.dp, g.text, true); Cell(degrees(store, d.low), 14.dp, g.soft) }
                }
            }
        }
        val old = ((System.currentTimeMillis() - w.at) / 60_000).coerceAtLeast(0)
        val since = when { old < 2 -> store.tr("هلق", "just now"); old < 90 -> store.tr("قبل ${minutesText(store, old)}", "${minutesText(store, old)} ago"); else -> store.tr("قبل ${(old + 30) / 60} ساعات", "${(old + 30) / 60} hours ago") }
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Cell(store.tr("من Open-Meteo، $since", "By Open-Meteo, $since"), 13.dp, g.soft) }
    }
}

/** The switch, the units and where it comes from, for the settings. */
@Composable
fun WeatherPart(store: Store, onCity: () -> Unit) {
    val on = Forecast.on(store)
    val city = Forecast.city(store).let { store.tr(it.ar, it.en) }
    Toggle(store.tr("الطقس بنوتشي", "Weather in Notchi"), store.tr("هاد الشي الوحيد بالتطبيق اللي بيستعمل الإنترنت", "The only thing in the app that uses the internet"), on) { Forecast.turn(store, it) }
    if (on && !NotchPage.WEATHER.on(store)) Card { Soft(store.tr("صفحة الطقس مطفية من قسم «الصفحات».", "The weather page is off under “Pages”.")) }
    Line(store.tr("المدينة", "City"), if (store.chosen) city else store.tr("لسا ما اخترتها", "Not chosen yet"), onCity) { Text(store.tr("غيّرها", "Change"), color = LocalGlass.current.accentText, fontWeight = FontWeight.Bold) }
    Choice(store.tr("الحرارة", "Temperature"), listOf(false to store.tr("مئوية", "Celsius"), true to store.tr("فهرنهايت", "Fahrenheit")), store.bool("weather_fahrenheit", false)) { store.set("weather_fahrenheit", it) }
    Choice(store.tr("الرياح", "Wind"), listOf("km" to store.tr("كم/س", "km/h"), "ms" to store.tr("م/ث", "m/s"), "mph" to store.tr("ميل/س", "mph")), store.string("weather_wind", "km")) { store.set("weather_wind", it) }
    Card { Soft(store.tr("الطقس من Open-Meteo، مرة بالساعة والشاشة شغّالة. بينبعت لهم مكان المدينة بالتقريب بس: لا موقعك، ولا اسمك، ولا أي شي من تلفونك.", "The weather is from Open-Meteo, once an hour while the screen is on. They are told roughly where the city is, and nothing else: not where you are, not your name, nothing from your phone.")) }
}
