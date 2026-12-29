package com.flix.deskmobile.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import android.content.Intent
import android.hardware.SensorManager
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Adhkar
import com.flix.deskmobile.Store
import com.flix.deskmobile.prayer.Prayer
import com.flix.deskmobile.qibla.Compass
import com.flix.deskmobile.qibla.Qibla
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

private val icons = mapOf("calendar" to "month", "widgets" to "widget", "notch" to "notch", "friend" to "friend", "look" to "look", "settings" to "settings")

@Composable
fun More(store: Store, go: (String) -> Unit) {
    Title(store.tr("المزيد", "More"))
    listOf(
        Triple("calendar", store.tr("التقويم الهجري", "Hijri calendar"), store.tr("المناسبات والأيام البيض", "Occasions and white days")),
        Triple("notch", store.tr("نوتشي", "Notchi"), store.tr("زجاج حول الكاميرا: موسيقى ومؤقت وإشعارات", "Glass around the camera: music, timer, notifications")),
        Triple("friend", store.tr("مشمش", "Mishmish"), store.tr("صغير وفروي، يمشي على شاشتك ويكتب لك", "Small and furry; he walks on your screen and writes to you")),
        Triple("widgets", store.tr("الويدجت", "Widgets"), store.tr("الشكل واللون والشفافية", "Style, colour, transparency")),
        Triple("look", store.tr("المظهر", "Appearance"), store.tr("الأشكال واللون واللغة", "Styles, colour, language")),
        Triple("settings", store.tr("الإعدادات", "Settings"), store.tr("المدينة والحساب والآيات", "City, method, sayings")),
    ).chunked(2).forEach { two ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            two.forEach { (id, title, sub) ->
                Card(Modifier.weight(1f), onClick = { go(id) }) {
                    Glyph(icons.getValue(id), LocalGlass.current.gold, 32.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(sub, fontSize = 13.sp, color = LocalGlass.current.soft, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    }
    Website(store)
}

/** The app's page on the internet: a touch opens it, and the button sends its address to somebody. Each language has its own, and so its own picture in a chat. */
@Composable
private fun Website(store: Store) {
    val context = LocalContext.current
    val page = "https://sattout-flix.github.io/Flix-Desk-Mobile/" + store.tr("", "en/")
    // A phone without a browser stays as it is.
    fun open(intent: Intent) { runCatching { context.startActivity(intent) } }
    Card(onClick = { open(Intent(Intent.ACTION_VIEW, Uri.parse(page))) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Glyph("globe", LocalGlass.current.gold, 32.dp)
            Column(Modifier.weight(1f)) {
                Text(store.tr("موقع أوّاب", "Awwab's website"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(store.tr("شاهده، أو أرسله لمن قد ينفعه", "See it, or send it to someone it may help"), fontSize = 13.sp, color = LocalGlass.current.soft)
            }
            Chip(store.tr("أرسله", "Send"), false) {
                val words = store.tr("أوّاب: الأذان والقرآن والأذكار لأندرويد، مجاني وبلا إعلانات.", "Awwab: adhan, Quran and adhkar for Android, free and without ads.")
                open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "$words\n$page"), null))
            }
        }
    }
}

@Composable
fun AdhkarMenu(store: Store, go: (String) -> Unit) {
    Title(store.tr("الأذكار", "Adhkar"))
    SkyCard(store, DAWN, Light(true, 0.3f), store.tr("أذكار الصباح", "Morning adhkar")) { go("adhkar_morning") }
    SkyCard(store, SUNSET, Light(false, 0.3f), store.tr("أذكار المساء", "Evening adhkar")) { go("adhkar_evening") }
    NotificationAsk(store)
    Toggle(store.tr("تذكير الصباح", "Morning reminder"), store.tr("بعد الفجر بـ 20 دقيقة", "20 minutes after fajr"), store.bool("adhkar_morning", false)) { store.set("adhkar_morning", it) }
    Toggle(store.tr("تذكير المساء", "Evening reminder"), store.tr("بعد العصر بـ 20 دقيقة", "20 minutes after asr"), store.bool("adhkar_evening", false)) { store.set("adhkar_evening", it) }
}

@Composable
private fun SkyCard(store: Store, sky: Sky, light: Light, title: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Box(Modifier.fillMaxWidth().height(170.dp).clip(shape).border(1.dp, Color.White.copy(alpha = 0.25f), shape).clickable(onClick = onClick)) {
        SkyScene(sky, light, moonDay(store), Color(0xFF0B0D14), Modifier.fillMaxSize(), 0.62f, if (store.english) 0.7f else 0.3f)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            if (store.english) Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) else Naskh(title, 30, color = Color.White)
            Text(store.tr("من حصن المسلم", "From Hisn al-Muslim"), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
        }
    }
}

@Composable
private fun Ring(value: Int, of: Int, wide: Int = 220, onTap: () -> Unit) {
    val g = LocalGlass.current
    Box(Modifier.size(wide.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onTap), Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val stroke = Stroke((size.width * 0.06f), cap = StrokeCap.Round)
            drawArc(g.text.copy(alpha = 0.14f), 0f, 360f, false, style = stroke)
            drawArc(g.accent, -90f, 360f * value / of.coerceAtLeast(1), false, style = stroke)
        }
        Text("$value/$of", fontSize = (wide * 0.21f).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AdhkarCounter(store: Store, morning: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    val list = remember(morning) { Adhkar.of(context, morning) }
    // Kept for the day, so leaving in the middle loses nothing.
    val key = "dhikr_${if (morning) "m" else "e"}_${store.today()}"
    var at by remember { mutableIntStateOf(store.int("${key}_at", 0).coerceIn(0, list.size)) }
    var count by remember { mutableIntStateOf(store.int("${key}_count", 0)) }
    fun move(to: Int, n: Int) { at = to; count = n; store.set("${key}_at", to); store.set("${key}_count", n) }

    Column(Modifier.fillMaxSize().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
        Title(if (morning) store.tr("أذكار الصباح", "Morning adhkar") else store.tr("أذكار المساء", "Evening adhkar"))
        if (at >= list.size) {
            Card(lit = true) { Text(store.tr("انتهيت، تقبّل الله", "Done. May it be accepted."), fontSize = 24.sp) }
            Chip(store.tr("من البداية", "Start again"), false) { move(0, 0) }
        } else {
            val d = list[at]
            Soft(store.tr("${at + 1} من ${list.size}", "${at + 1} of ${list.size}"))
            val tap = {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                if (count + 1 >= d.times) move(at + 1, 0) else move(at, count + 1)
            }
            // Only the words scroll, and each dhikr opens at its beginning; the counter stays under the thumb.
            key(at) {
                Box(Modifier.weight(1f).fade(0.dp, 16.dp).verticalScroll(rememberScrollState()).padding(bottom = 14.dp)) {
                    Card(onClick = tap) {
                        Text(d.text.replace('{', '﴿').replace('}', '﴾'), fontSize = 23.sp, lineHeight = 42.sp)
                        if (d.note.isNotEmpty()) Soft(d.note)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), Alignment.Center) { if (at > 0) Chip(store.tr("السابق", "Back"), false) { move(at - 1, 0) } }
                Ring(count, d.times, 132, tap)
                Box(Modifier.weight(1f), Alignment.Center) { Chip(store.tr("تخطّي", "Skip"), false) { move(at + 1, 0) } }
            }
        }
    }
}

@Composable
fun Tasbih(store: Store) {
    val view = LocalView.current
    val words = com.flix.deskmobile.notch.TASBIH
    val which = store.int("tasbih_word", 0)
    val count = store.int("tasbih_count", 0)
    val goal = store.int("tasbih_goal", 33)
    val tap = {
        val n = count + 1
        view.performHapticFeedback(if (n % goal == 0) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
        store.set("tasbih_count", n)
    }
    Column(Modifier.fillMaxSize().padding(top = 14.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Title(store.tr("السبحة", "Tasbih"))
        Chips(words.indices.map { it to words[it] }, { it == which }) { store.set("tasbih_word", it); store.set("tasbih_count", 0) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(store.tr("العدد في كل جولة", "Count per round"), Modifier.weight(1f), fontSize = 17.sp)
            Chips(listOf(33, 99, 100).map { it to "$it" }, { it == goal }) { store.set("tasbih_goal", it) }
        }
        // The whole card counts, so there is no need to look for the button.
        Card(Modifier.weight(1f), onClick = tap) {
            Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(words[which], fontSize = 30.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Ring(if (count == 0) 0 else (count - 1) % goal + 1, goal, 210, tap)
                Soft(store.tr("المس أي مكان في البطاقة للعدّ", "Tap anywhere on the card to count"))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(store.tr("المجموع: $count", "Total: $count"), Modifier.weight(1f), fontSize = 18.sp)
            Chip(store.tr("تصفير", "Reset"), false) { store.set("tasbih_count", 0) }
        }
    }
}

/** "7 أيام", "يومين", "15 يوم". */
fun daysIn(store: Store, n: Int) = if (store.english) (if (n == 1) "1 day" else "$n days") else when (n) { 1 -> "يوم واحد"; 2 -> "يومان"; in 3..10 -> "$n أيام"; else -> "$n يومًا" }

@Composable
fun QiblaPage(store: Store) {
    val context = LocalContext.current
    val g = LocalGlass.current
    val city = store.city
    val bearing = remember(city) { Qibla.bearing(city.lat, city.lng).toFloat() }
    var heading by remember { mutableStateOf<Float?>(null) }
    var unreliable by remember { mutableStateOf(false) }
    var missing by remember { mutableStateOf(false) }
    DisposableEffect(city) {
        val compass = Compass(context.getSystemService(SensorManager::class.java), city.lat, city.lng) { h, u -> heading = h; unreliable = u }
        missing = !compass.start()
        onDispose { compass.stop() }
    }
    val h = heading ?: 0f
    val off = ((bearing - h + 540f) % 360f) - 180f
    val aligned = heading != null && kotlin.math.abs(off) < 4f

    val letter = androidx.compose.ui.text.rememberTextMeasurer()
    Title(store.tr("القبلة", "Qibla"))
    Soft(store.tr(city.ar, city.en) + " · " + store.tr("${Qibla.distanceKm(city.lat, city.lng).toInt()} كم إلى الكعبة", "${Qibla.distanceKm(city.lat, city.lng).toInt()} km to the Kaaba"))
    Box(Modifier.fillMaxWidth().aspectRatio(1f).glass(g, 200, lit = aligned), Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(18.dp)) {
            val r = size.minDimension / 2
            // The dial turns with the phone; the top mark stays.
            rotate(-h) {
                for (a in 0 until 360 step 15) rotate(a.toFloat()) {
                    drawLine(g.text.copy(alpha = if (a % 90 == 0) 0.9f else 0.35f), Offset(center.x, center.y - r), Offset(center.x, center.y - r + if (a % 90 == 0) 22.dp.toPx() else 10.dp.toPx()), 2.dp.toPx())
                }
                val north = letter.measure(store.tr("ش", "N"), TextStyle(color = Color(0xFFE5484D), fontSize = 19.sp, fontWeight = FontWeight.Bold))
                drawText(north, topLeft = Offset(center.x - north.size.width / 2f, center.y - r + 24.dp.toPx()))
                rotate(bearing) {
                    drawLine(g.accent, center, Offset(center.x, center.y - r * 0.68f), 10.dp.toPx(), StrokeCap.Round)
                    val s = 34.dp.toPx()
                    val corner = Offset(center.x - s / 2, center.y - r * 0.68f - s)
                    drawRoundRect(Color.Black, corner, Size(s, s), CornerRadius(5.dp.toPx()))
                    drawRect(Color(0xFFD4AF37), Offset(corner.x, corner.y + s * 0.22f), Size(s, s * 0.14f))
                }
            }
            drawCircle(g.accent, 9.dp.toPx())
            // The mark that stays: the Kaaba has to come under it.
            val t = 15.dp.toPx()
            drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(center.x - t, center.y - r - 14.dp.toPx()); lineTo(center.x + t, center.y - r - 14.dp.toPx()); lineTo(center.x, center.y - r + 8.dp.toPx()); close() }, if (aligned) Color(0xFF2FAE66) else g.gold)
        }
    }
    Card(lit = aligned) {
        Text(when {
            missing -> store.tr("لا يوجد حسّاس بوصلة في هذا الجهاز", "No compass sensor")
            aligned -> store.tr("أنت باتجاه القبلة ✓", "You are facing the qibla ✓")
            off > 0 -> store.tr("استدر يمينًا ${off.toInt()}°", "Turn right ${off.toInt()}°")
            else -> store.tr("استدر يسارًا ${-off.toInt()}°", "Turn left ${-off.toInt()}°")
        }, Modifier.fillMaxWidth(), fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Soft(store.tr("القبلة على زاوية ${bearing.toInt()}° من الشمال", "The qibla is ${bearing.toInt()}° from north"), Modifier.fillMaxWidth().wrapContentWidth())
        if (unreliable) Text(store.tr("الحسّاس يحتاج إلى معايرة: حرّك الهاتف على شكل 8", "Calibrate: move the phone in a figure of 8"), color = g.accentText)
        Soft(store.tr("ضع الهاتف مسطّحًا وبعيدًا عن المعادن", "Hold the phone flat, away from metal"), Modifier.fillMaxWidth().wrapContentWidth())
    }
}

@Composable
fun Imsakiya(store: Store) {
    val today = store.today()
    val now = HijrahDate.from(today)
    val year = now.get(ChronoField.YEAR) + if (now.get(ChronoField.MONTH_OF_YEAR) > 9) 1 else 0
    val days = remember(year, store.city, store.method) {
        var d = LocalDate.from(HijrahDate.of(year, 9, 1))
        val shift = store.int("hijri_shift", 0)
        d = d.minusDays(shift.toLong())
        List(HijrahDate.of(year, 9, 1).lengthOfMonth()) { d.plusDays(it.toLong()).let { date -> date to store.times(date) } }
    }
    val g = LocalGlass.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Title(store.tr("إمساكية رمضان $year", "Ramadan $year"))
            Soft(store.tr("حسابية، وبداية الشهر حسب تقويم أم القرى", "Calculated; month start follows Umm al-Qura"))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                listOf(store.tr("اليوم", "Day"), store.tr("التاريخ", "Date"), store.tr("الإمساك", "Fajr"), store.tr("الإفطار", "Iftar")).forEach {
                    Text(it, Modifier.weight(1f), color = g.gold, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
        items(days.size) { i ->
            val (date, t) = days[i]
            Row(Modifier.fillMaxWidth().glass(g, 16, lit = date == today).padding(14.dp)) {
                listOf("${i + 1}", "${date.dayOfMonth}/${date.monthValue}", store.clock(t[Prayer.FAJR.ordinal]), store.clock(t[Prayer.MAGHRIB.ordinal])).forEach {
                    Text(it, Modifier.weight(1f), fontSize = 18.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private val occasions = listOf(
    Triple(1, 1, "رأس السنة الهجرية" to "Hijri new year"), Triple(1, 10, "عاشوراء" to "Ashura"),
    Triple(9, 1, "أول رمضان" to "Ramadan begins"), Triple(10, 1, "عيد الفطر" to "Eid al-Fitr"),
    Triple(12, 9, "يوم عرفة" to "Day of Arafah"), Triple(12, 10, "عيد الأضحى" to "Eid al-Adha"),
)

@Composable
fun HijriPage(store: Store) {
    val today = store.today()
    val shift = store.int("hijri_shift", 0).toLong()
    val hijri = HijrahDate.from(today.plusDays(shift))
    Title(store.tr("التقويم الهجري", "Hijri calendar"))
    Card(lit = true) {
        Text(store.hijri(), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Soft(store.date())
    }
    val year = hijri.get(ChronoField.YEAR)
    val white = (0..1).flatMap { ahead ->
        val month = hijri.plus(ahead.toLong(), java.time.temporal.ChronoUnit.MONTHS)
        listOf(13, 14, 15).map { LocalDate.from(HijrahDate.of(month.get(ChronoField.YEAR), month.get(ChronoField.MONTH_OF_YEAR), it)).minusDays(shift) }
    }.filter { !it.isBefore(today) }.take(3)
    Card {
        Text(store.tr("الأيام البيض القادمة", "Next white days"), fontSize = 20.sp)
        white.forEach { Soft(store.date(it)) }
    }
    (year..year + 1).flatMap { y -> occasions.map { LocalDate.from(HijrahDate.of(y, it.first, it.second)).minusDays(shift) to it.third } }
        .filter { !it.first.isBefore(today) }.take(6)
        .forEach { (date, name) ->
            val left = date.toEpochDay() - today.toEpochDay()
            Line(store.tr(name.first, name.second), store.date(date)) { Text(daysIn(store, left.toInt()), color = LocalGlass.current.accentText) }
        }
    Stepper(store.tr("تعديل التاريخ (رؤية الهلال)", "Date correction"), store.int("hijri_shift", 0), range = -2..2) { store.set("hijri_shift", it) }
}
