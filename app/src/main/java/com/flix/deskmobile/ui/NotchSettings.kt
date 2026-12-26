package com.flix.deskmobile.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.flix.deskmobile.Store
import com.flix.deskmobile.notch.*
import com.flix.deskmobile.tiles.addNotchTile
import kotlinx.coroutines.delay

// ---------- A stage for the settings ----------

/** Something to show where nothing real is going on. */
class Sample(private val store: Store) {
    private val cover = sampleCover()
    val song = Song(store.tr("غروب على البحر", "Sunset by the sea"), store.tr("فرقة آية", "Aya Band"), cover, true, 62_000, SystemClock.elapsedRealtime(), 214_000, true, true, true, "Music")
    val timer = Countdown(600_000, SystemClock.elapsedRealtime() + 272_000, null)
    val prayer = store.next().let { NextPrayer(it.first, it.second) }
    val power = Power(78, false, null)
    val charging = Power(78, true, 35)
    val notes = listOf(
        Note("a", store.tr("رسائل", "Messages"), null, store.tr("أحمد", "Ahmad"), store.tr("وصلت عالبيت، بستناك على الغدا", "I am home, waiting for you for lunch"), System.currentTimeMillis() - 120_000),
        Note("b", store.tr("بريد", "Mail"), null, store.tr("فاتورة الشهر", "Monthly bill"), store.tr("الفاتورة جاهزة ومدفوعة", "Your bill is ready and paid"), System.currentTimeMillis() - 2_460_000),
        Note("c", store.tr("تقويم", "Calendar"), null, store.tr("موعد الدكتور", "Doctor"), store.tr("بكرا الساعة 10:30", "Tomorrow at 10:30"), System.currentTimeMillis() - 7_800_000),
    )
    val all = NotchState(song, null, prayer, power, notes)
    /** For pictures, in which nothing should move. */
    val still = all.copy(song = song.copy(playing = false))
}

/** The buttons of the preview work, but only on the preview. */
class Rehearsal(first: NotchState) : NotchActions {
    var state by mutableStateOf(first)
    var event by mutableStateOf<NotchEvent?>(null)
    private fun song(change: Song.() -> Song) { state = state.copy(song = state.song?.change()) }
    private val now get() = SystemClock.elapsedRealtime()
    private fun Song.here() = if (playing) position + now - at else position
    override fun playPause() = song { copy(playing = !playing, position = here(), at = now) }
    override fun next() = song { copy(position = 0, at = now) }
    override fun previous() = next()
    override fun seek(position: Long) = song { copy(position = position, at = now) }
    override fun startTimer(length: Long) { state = state.copy(timer = Countdown(length, now + length, null)) }
    override fun pauseTimer() { state = state.copy(timer = state.timer?.let { it.copy(left = it.endsAt - now) }) }
    override fun resumeTimer() { state = state.copy(timer = state.timer?.let { it.copy(endsAt = now + (it.left ?: 0), left = null) }) }
    override fun stopTimer() { state = state.copy(timer = null, ringing = false) }
    fun ring() { state = state.copy(timer = null, ringing = true); event = NotchEvent.TimerDone }
    override fun openNote(key: String) = dismissNote(key)
    override fun dismissNote(key: String) { state = state.copy(notes = state.notes.filter { it.key != key }) }
    override fun openApp(page: String) {}
}

/** The sunset from the Windows program's Notchi, drawn here. */
private fun sampleCover(): Bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888).also { b ->
    val c = android.graphics.Canvas(b)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 200f, intArrayOf(0xFF4B2C82.toInt(), 0xFFB23F7F.toInt(), 0xFFF4845F.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, 240f, 240f, p)
    p.shader = null
    p.color = 0xFFFFE0A3.toInt(); c.drawCircle(120f, 128f, 40f, p)
    p.color = 0xFF2B1748.toInt(); c.drawRect(0f, 160f, 240f, 240f, p)
    p.color = 0x66FFE0A3; for (k in 0..4) c.drawRoundRect(92f + k * 6f, 170f + k * 13f, 148f - k * 6f, 175f + k * 13f, 3f, 3f, p)
}

/** The camera, as black as it is, with the faint lens inside. */
fun DrawScope.camera(h: Hole) {
    val c = Offset(h.x, h.y)
    drawCircle(Color.Black, h.radius, c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF26324A), Color(0xFF0A0D14), Color.Black), c, h.radius * 0.62f), h.radius * 0.62f, c)
    drawCircle(Color.White.copy(alpha = 0.28f), h.radius * 0.10f, c + Offset(-h.radius * 0.20f, -h.radius * 0.22f))
}

/** The top of a phone: its frame, a wallpaper, the clock and the hole. */
@Composable
fun PhoneTop(store: Store, modifier: Modifier = Modifier, radius: Dp = 42.dp, content: @Composable BoxScope.(Hole) -> Unit) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(topStart = radius, topEnd = radius)
    BoxWithConstraints(modifier.clip(shape).background(Brush.linearGradient(if (g.dark) listOf(Color(0xFF5A3140), Color(0xFF253A6B), Color(0xFF12203E)) else listOf(Color(0xFFF1C79B), Color(0xFFB8C4DC), Color(0xFF7FA3C4))))
        .border(3.dp, if (g.dark) Color(0xFF454B59) else Color(0xFF14161C), shape), AbsoluteAlignment.TopLeft) {
        val hole = with(LocalDensity.current) { Hole(constraints.maxWidth / 2f, 22.dp.toPx(), 8.dp.toPx()) }
        val ink = if (g.dark) Color.White else Color(0xFF1B1A17)
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(store.clock(store.now(), false), color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) { Text("78%", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold); Mark("battery", ink, 18.dp) }
        }
        content(hole)
        Spacer(Modifier.fillMaxSize().drawWithContent { camera(hole) })
    }
}

/** The status bar of the drawn phone. */
private val BAR = 44.dp

/** A style as it really looks when open, but standing still. */
@Composable
fun NotchPicture(store: Store, style: Int, sample: Sample) {
    val dark = LocalGlass.current.dark
    val skin = skin(store, dark, style)
    PhoneTop(store, Modifier.fillMaxSize(), 0.dp) { hole ->
        val density = LocalDensity.current
        val shoulder = density.shoulder(hole, with(density) { BAR.toPx() })
        val o = with(density) { Outline(hole, Offset(12.dp.toPx() - hole.x, hole.x - 12.dp.toPx()), neck(hole), hole.radius + 5.dp.toPx(), 304.dp.toPx() - hole.y, shoulder, 34.dp.toPx(), density) }
        CompositionLocalProvider(LocalSkin provides skin, LocalGlass provides skin.g, LocalContentColor provides skin.g.text) {
            Box(Modifier.fillMaxSize().drawWithContent {
                val path = Path().also { o.trace(it) }
                notchBody(skin, o, path, store.english)
                clipPath(path) {
                    if (skin.style == NOTCH_GOLD) drawPath(girihPath(size, 42.dp.toPx()), skin.g.accent.copy(alpha = if (skin.g.dark) 0.12f else 0.13f), style = Stroke(1.dp.toPx()))
                    this@drawWithContent.drawContent()
                }
                notchEdge(skin, o, path)
            }) {
                Box(Modifier.padding(start = 30.dp, end = 30.dp, top = 64.dp)) { MusicPage(store, sample.still.song, Rehearsal(sample.still)) }
                Box(Modifier.padding(top = 252.dp)) { PageMarks(store, notchOrder(store), { 0f }, null) }
            }
        }
    }
}

// ---------- The page ----------

@Composable
fun NotchSettings(store: Store, version: Int) {
    val context = LocalContext.current
    val sample = remember(store.english) { Sample(store) }
    val on = store.bool("notch_on", false)
    // Looked at again each time one comes back from the phone's settings.
    var seen by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(on) { seen++; NotchService.sync(context); onPauseOrDispose { } }
    val allowed = remember(seen) { NotchService.allowed(context) }
    var open by remember { mutableStateOf(false) }
    // The open preview leaves little of the page, so it makes room as soon as somebody goes on reading.
    val scrolled = remember { object : NestedScrollConnection { override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (available.y != 0f) open = false; return Offset.Zero } } }
    Column(Modifier.fillMaxSize().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Title(store.tr("نوتشي", "Notchi"))
            Soft(store.tr("المس تحت الكاميرا أو جرّب الأزرار", "Touch below the camera or try the buttons"), Modifier.weight(1f))
        }
        var part by rememberSaveable { mutableIntStateOf(0) }
        Preview(store, sample, open, part == 3) { open = it }
        // One thing at a time, or the page would have no end.
        val parts = listOf(store.tr("الصفحات", "Pages"), store.tr("الأذكار", "Adhkar"), store.tr("الشكل", "Look"), store.tr("وهو مسكّر", "Closed"), store.tr("التنبيهات", "Messages"), store.tr("الماء والمؤقت", "Water, timer"), store.tr("الطقس", "Weather"))
        // The chosen one is always wholly in sight.
        val seat = remember { List(parts.size) { BringIntoViewRequester() } }
        LaunchedEffect(part) { seat[part].bringIntoView() }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { parts.forEachIndexed { i, name -> Box(Modifier.bringIntoViewRequester(seat[i])) { Chip(name, i == part) { part = i } } } }
        Box(Modifier.weight(1f).nestedScroll(scrolled).fade(8.dp, 0.dp)) { key(part) { Page {
            when (part) {
                0 -> {
                    Toggle(store.tr("تشغيل نوتشي", "Notchi on"), if (on && !allowed) store.tr("ناقص إذن", "A permission is missing") else store.tr("زجاج حوالين الكاميرا، المس تحتها شوي ليكبر", "Glass around the camera; touch just below it and it grows"), on) { store.set("notch_on", it) }
                    if (on) Permissions(store, allowed, seen)
                    PageRows(store)
                    if (Build.VERSION.SDK_INT >= 33) Line(store.tr("زر نوتشي باللوحة السريعة", "Notchi in the quick panel"), null, { addNotchTile(context) }) { Text(store.tr("أضفه", "Add"), color = LocalGlass.current.accentText, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                }
                1 -> DhikrPart(store)
                2 -> LookPart(store, sample)
                3 -> ClosedPart(store)
                4 -> TellPart(store)
                5 -> DayPart(store)
                else -> { var city by remember { mutableStateOf(false) }; WeatherPart(store) { city = true }; if (city) CitySheet(store) { city = false } }
            }
            Spacer(Modifier.height(10.dp))
        } } }
    }
}

@Composable
private fun Part(title: String, sub: String? = null, content: @Composable ColumnScope.() -> Unit) = Card {
    Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    if (sub != null) Soft(sub)
    Spacer(Modifier.height(10.dp))
    content()
}

@Composable
private fun DhikrPart(store: Store) {
    val on = store.bool("notch_dhikr", true)
    Toggle(store.tr("أذكار بنوتشي", "Adhkar in Notchi"), store.tr("ذكر قصير بيطلع من وقت لوقت، بدون صوت", "A short dhikr now and then, without a sound"), on) { store.set("notch_dhikr", it) }
    if (!on) return
    if (!NotchPage.DHIKR.on(store)) Card { Soft(store.tr("صفحة الأذكار مطفية من قسم «الصفحات»، فما بيطلع شي.", "The adhkar page is off under “Pages”, so nothing shows up.")) }
    Choice(store.tr("كل قديش", "How often"), listOf(1 to store.tr("دقيقة", "1 minute"), 5 to store.tr("5 دقايق", "5 minutes"), 10 to store.tr("10 دقايق", "10 minutes"), 15 to store.tr("ربع ساعة", "15 minutes"), 30 to store.tr("نص ساعة", "30 minutes"), 60 to store.tr("ساعة", "1 hour")), store.int("notch_dhikr_gap", 15)) { store.set("notch_dhikr_gap", it) }
    Part(store.tr("شو بيطلع", "What comes up")) {
        val names = listOf("forgive" to store.tr("استغفار", "Forgiveness"), "praise" to store.tr("تسبيح وذكر", "Praise"), "salat" to store.tr("الصلاة على النبي ﷺ", "Blessings on the Prophet ﷺ"))
        val kinds = store.string("notch_dhikr_kinds", DHIKR.keys.joinToString(",")).split(',').filter { it.isNotEmpty() }.toSet()
        Chips(names, { it in kinds }) { k -> store.set("notch_dhikr_kinds", (if (k in kinds) kinds - k else kinds + k).joinToString(",")) }
        Spacer(Modifier.height(14.dp))
        Soft(store.tr("أذكار بتكتبها أنت، واحد بكل سطر:", "Your own, one on each line:"))
        Spacer(Modifier.height(6.dp))
        var own by remember { mutableStateOf(store.string("notch_dhikr_own", "")) }
        val g = LocalGlass.current
        BasicTextField(own, { own = it.take(2000); store.set("notch_dhikr_own", own) }, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(g.text.copy(alpha = 0.08f)).border(1.dp, g.text.copy(alpha = 0.16f), RoundedCornerShape(16.dp)).heightIn(min = 76.dp).padding(14.dp),
            textStyle = TextStyle(color = g.text, fontSize = 17.sp, lineHeight = 27.sp), cursorBrush = SolidColor(g.accentText))
    }
}

@Composable
private fun LookPart(store: Store, sample: Sample) {
    val style = store.int("notch_style", 0)
    Pictures(store.tr("الشكل", "Style"), NOTCH_STYLES.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, style, 2, 384, 326, { store.set("notch_style", it) }) { NotchPicture(store, it, sample) }
    // Ornament is gold, and black is not to be seen through.
    if (style != NOTCH_GOLD) Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(store.tr("اللون", "Colour"), Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Chip(store.tr("لون التطبيق", "The app's colour"), !store.prefs.contains("notch_color")) { store.prefs.edit().remove("notch_color").apply() }
        }
        Spacer(Modifier.height(12.dp))
        Colors(store, store.int("notch_color", store.int("accent", ACCENT.toInt()))) { store.set("notch_color", it) }
    }
    if (style == 0 || style == NOTCH_TINTED) Card {
        val kept = 100f - store.int("notch_alpha", NOTCH_USUAL).coerceIn(NOTCH_LEAST, 100)
        var clear by remember(kept) { mutableFloatStateOf(kept) }
        Text(store.tr("الشفافية وهو مسكّر: ${clear.toInt()}%", "Transparency while closed: ${clear.toInt()}%"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Slider(clear, { clear = it }, valueRange = 0f..(100f - NOTCH_LEAST), onValueChangeFinished = { store.set("notch_alpha", 100 - clear.toInt()) })
        Soft(store.tr("لما يكبر بيصير شبه معتم، حتى يضل الكلام واضح.", "When it grows it is nearly solid, so the writing stays clear."))
    }
    val edge = store.bool("notch_edge_on", true)
    Toggle(store.tr("الضو المتحرك", "Moving light"), store.tr("ضو على حافته لما يجي شي جديد", "A light on its edge when something new comes"), edge) { store.set("notch_edge_on", it) }
    if (edge) Card {
        Text(store.tr("حركته", "How it moves"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(NOTCH_EDGES.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, { it == store.int("notch_edge", 0) }) { store.set("notch_edge", it) }
        Spacer(Modifier.height(14.dp))
        Text(store.tr("سرعته", "Speed"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(listOf(1 to store.tr("هادي", "Calm"), 2 to store.tr("عادي", "Usual"), 3 to store.tr("سريع", "Fast")), { it == store.int("notch_edge_speed", 2) }) { store.set("notch_edge_speed", it) }
        Spacer(Modifier.height(14.dp))
        Text(store.tr("مع الموسيقى", "With music"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(listOf(0 to store.tr("لا", "No"), 1 to store.tr("أول الأغنية", "When a song starts"), 2 to store.tr("طول الأغنية", "All the time")), { it == store.int("notch_edge_music", 1) }) { store.set("notch_edge_music", it) }
        if (store.int("notch_edge_music", 1) == 2) { Spacer(Modifier.height(6.dp)); Soft(store.tr("طول الأغنية بياخد من البطارية أكتر شوي.", "All the time takes a little more of the battery.")) }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(store.tr("لونه", "Colour"), Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Chip(store.tr("تلقائي", "Automatic"), store.int("notch_edge_color", 0) == 0) { store.set("notch_edge_color", 0) }
        }
        Spacer(Modifier.height(12.dp))
        Colors(store, store.int("notch_edge_color", 0)) { store.set("notch_edge_color", it) }
    }
}

@Composable
private fun ClosedPart(store: Store) {
    val rests = store.int("notch_closed", NOTHING)
    Choice(store.tr("شو بيبين وهو مسكّر", "What shows while closed"), listOf(NOTHING to store.tr("ولا شي", "Nothing"), EYES to store.tr("عيون", "Eyes"), FACTS to store.tr("معلومات", "Facts")), rests) { store.set("notch_closed", it) }
    if (rests == EYES) {
        val dark = LocalGlass.current.dark
        val skin = skin(store, dark)
        Pictures(store.tr("شكل العيون", "Eyes"), NOTCH_EYES.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, store.int("notch_eyes", 0), 4, 100, 62, { store.set("notch_eyes", it) }) { shape ->
            Canvas(Modifier.size(100.dp, 62.dp)) {
                val c = Offset(size.width / 2, size.height / 2)
                val ground = lerp(skin.fill.first(), skin.fill.last(), 0.5f).copy(alpha = 1f)
                val half = if (shape == ONE_EYE) 21.dp.toPx() else 42.dp.toPx()
                drawRoundRect(ground, Offset(c.x - half, c.y - 17.dp.toPx()), androidx.compose.ui.geometry.Size(2 * half, 34.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(17.dp.toPx()))
                camera(Hole(c.x, c.y, 9.dp.toPx()))
                if (shape == ONE_EYE) drawCircle(eyesColour(store, skin), 12.dp.toPx(), c, style = Stroke(3.dp.toPx()))
                else for (s in listOf(-1f, 1f)) eye(shape, c + Offset(s * 25.dp.toPx(), 0f), 17.dp.toPx(), eyesColour(store, skin), ground, Offset(0.4f, 0f), 1f, s)
            }
        }
        Card {
            val colour = store.int("notch_eyes_color", 0)
            Text(store.tr("لون العيون", "Colour of the eyes"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Chips(listOf(0 to store.tr("عادي", "Usual"), 1 to store.tr("لون نوتشي", "Notchi's colour")), { it == colour }) { store.set("notch_eyes_color", it) }
            Spacer(Modifier.height(12.dp))
            Colors(store, colour) { store.set("notch_eyes_color", it) }
        }
        Card { Soft(store.tr("بيرمش وبيتطلع حواليه، وبالليل بيصير نعسان.", "It blinks and looks about, and at night it gets sleepy.")) }
    }
    if (rests == FACTS) {
        val all = NOTCH_FACTS.map { it.key to store.tr(it.value.first, it.value.second) }
        Choice(store.tr("على اليمين", "On the left"), all, fact(store, true)) { store.set("notch_fact_a", it) }
        Choice(store.tr("على الشمال", "On the right"), all, fact(store, false)) { store.set("notch_fact_b", it) }
    }
    if (rests != NOTHING) Card { Soft(store.tr("بيصير أعرض شوي حوالين الكاميرا. إذا بدك ياه ديّق، اختار «ولا شي».", "It gets a little wider around the camera. For the slim one choose “Nothing”.")) }
}

@Composable
private fun TellPart(store: Store) {
    val calm = store.bool("notch_calm", false)
    Toggle(store.tr("الوضع الهادي", "Calm mode"), store.tr("ما بيقول شي لحاله، إلا الصلاة والمؤقت والتذكيرات", "It says nothing by itself but prayers, timers and reminders"), calm) { store.set("notch_calm", it) }
    if (!calm) listOf(
        Triple("notes", store.tr("إشعارات التطبيقات", "Notifications of apps"), store.tr("المهمة منها بس", "Only the important ones")), Triple("songs", store.tr("أغنية جديدة", "A new song"), null),
        Triple("charge", store.tr("الشاحن", "Charger"), null), Triple("headset", store.tr("السماعة اتصلت أو انفصلت", "Earphones come or go"), null),
    ).forEach { (key, name, sub) -> Toggle(name, sub, store.bool("notch_tell_$key", true)) { store.set("notch_tell_$key", it) } }
    Choice(store.tr("قديش بتضل الرسالة", "How long a message stays"), listOf(3, 5, 7, 10).map { it to store.tr(if (it <= 10) "$it ثواني" else "$it ثانية", "$it seconds") }, store.int("notch_seconds", 5)) { store.set("notch_seconds", it) }
}

@Composable
private fun DayPart(store: Store) {
    val context = LocalContext.current
    fun water(key: String, value: Int) { store.set(key, value); Everyday.schedule(context) }
    fun hour(h: Int) = store.clock(java.time.LocalDate.now().atTime(h, 0).atZone(java.time.ZoneId.systemDefault()))
    Part(store.tr("الماء", "Water"), store.tr("هدفك باليوم", "Your goal for the day")) {
        Chips(listOf(1500, 2000, 2500, 3000).map { it to store.tr("${it / 1000.0} لتر", "${it / 1000.0} l").replace(".0", "") }, { it == store.int("water_goal", 2000) }) { water("water_goal", it) }
        Spacer(Modifier.height(14.dp))
        Soft(store.tr("الكاسة", "One glass"))
        Spacer(Modifier.height(6.dp))
        Chips(listOf(150, 200, 250, 330, 500).map { it to store.tr("$it مل", "$it ml") }, { it == store.int("water_glass", 250) }) { water("water_glass", it) }
        Spacer(Modifier.height(14.dp))
        Soft(store.tr("ذكّرني كل", "Remind me every"))
        Spacer(Modifier.height(6.dp))
        val every = store.int("water_every", 0)
        Chips(listOf(0 to store.tr("بدون", "Never"), 60 to store.tr("ساعة", "1 hour"), 90 to store.tr("ساعة ونص", "1½ hours"), 120 to store.tr("ساعتين", "2 hours")), { it == every }) { if (it > 0 && every == 0) store.prefs.edit().putLong("water_at", System.currentTimeMillis()).apply(); water("water_every", it) }
    }
    if (store.int("water_every", 0) > 0) Card {
        Stepper(store.tr("من الساعة", "From"), store.int("water_from", 9), hour(store.int("water_from", 9)), range = 5..14) { water("water_from", it) }
        Spacer(Modifier.height(8.dp))
        Stepper(store.tr("لحد الساعة", "Until"), store.int("water_to", 21), hour(store.int("water_to", 21)), range = 15..23) { water("water_to", it) }
    }
    Part(store.tr("مؤقت التركيز", "Focus timer"), store.tr("تركيز وراحة ورا بعض، من صفحة المؤقت", "Focus and breaks in turn, from the timer's page")) {
        Soft(store.tr("التركيز", "Focus"))
        Spacer(Modifier.height(6.dp))
        Chips(listOf(15, 25, 45, 60).map { it to minutesText(store, it.toLong()) }, { it == store.int("focus_long", 25) }) { store.set("focus_long", it) }
        Spacer(Modifier.height(14.dp))
        Soft(store.tr("الراحة القصيرة", "Short break"))
        Spacer(Modifier.height(6.dp))
        Chips(listOf(3, 5, 10).map { it to minutesText(store, it.toLong()) }, { it == store.int("focus_short", 5) }) { store.set("focus_short", it) }
        Spacer(Modifier.height(14.dp))
        Soft(store.tr("الراحة الطويلة بعد 4 جولات", "Long break after 4 rounds"))
        Spacer(Modifier.height(6.dp))
        Chips(listOf(15, 20, 30).map { it to minutesText(store, it.toLong()) }, { it == store.int("focus_rest", 15) }) { store.set("focus_rest", it) }
    }
    Choice(store.tr("أول يوم بالأسبوع", "First day of the week"), listOf(0 to store.tr("تلقائي", "Automatic"), 1 to store.tr("السبت", "Saturday"), 2 to store.tr("الأحد", "Sunday"), 3 to store.tr("الاثنين", "Monday")), store.int("calendar_week", 0)) { store.set("calendar_week", it) }
}

/** The real Notchi on a drawn phone. Below it, what it greets can be tried. */
@Composable
private fun Preview(store: Store, sample: Sample, open: Boolean, rests: Boolean, onOpen: (Boolean) -> Unit) {
    val g = LocalGlass.current
    val density = LocalDensity.current
    val stage = remember(sample) { Rehearsal(sample.all) }
    // Where one chooses how it looks at rest, nothing plays.
    LaunchedEffect(rests) { stage.state = stage.state.copy(song = if (rests) null else sample.song.copy(at = SystemClock.elapsedRealtime()), timer = null) }
    // It makes no sound here, so nobody would look for the end of it.
    LaunchedEffect(stage.state.ringing) { if (stage.state.ringing) { delay(10_000); stage.stopTimer() } }
    // The buttons keep clear of a greeting, whose height goes with the phone's letters.
    val under = BAR + 10.dp + density.greeting()
    val full = 418.dp
    val tall by animateDpAsState(if (open) full else under + with(density) { 14.sp.toDp() * 1.4f } + 76.dp, spring(0.85f, 340f), label = "stage")
    // It melts into the page below.
    Box(Modifier.fillMaxWidth().height(tall).fade(0.dp, 18.dp).clip(RoundedCornerShape(topStart = 42.dp, topEnd = 42.dp))) {
        Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) {
            PhoneTop(store, Modifier.fillMaxWidth().height(full)) { hole ->
                if (!open) Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = under)) {
                    fun greet(e: NotchEvent) { stage.event = null; stage.event = e }
                    // A copy with a new time counts as a new event.
                    listOf<Triple<String, String, () -> Unit>>(
                        Triple("NOTIFY", store.tr("إشعار", "Alert")) { greet(NotchEvent.NewNote(sample.notes[0].copy(time = System.currentTimeMillis()))) },
                        Triple("music", store.tr("أغنية", "Song")) { stage.state = stage.state.copy(song = if (stage.state.song != null) null else sample.song.copy(at = SystemClock.elapsedRealtime())) },
                        Triple("beads", store.tr("ذكر", "Dhikr")) { Everyday.dhikr(store)?.let { greet(NotchEvent.Dhikr(it)) } },
                        Triple("timer", store.tr("مؤقت", "Timer")) { if (stage.state.ringing) stage.stopTimer() else if (stage.state.timer == null) stage.startTimer(272_000) else stage.ring() },
                        Triple("bolt", store.tr("شحن", "Charge")) { val on = !stage.state.power.charging; stage.state = stage.state.copy(power = if (on) sample.charging else sample.power); if (on) greet(NotchEvent.Charging(sample.charging)) },
                        Triple(sample.prayer.prayer.name, store.tr("صلاة", "Prayer")) { greet(NotchEvent.PrayerSoon(sample.prayer.copy(at = store.now().plusMinutes(10)), 10)) },
                    ).forEach { (mark, label, act) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClick = act).padding(vertical = 4.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background((if (g.dark) Color.Black else Color.White).copy(alpha = 0.34f)).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape), Alignment.Center) { Mark(mark, g.text, 23.dp) }
                            Text(label, color = g.text, fontSize = 14.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
                Notch(store, stage.state, stage.event, open, density.raised(hole), stage, { onOpen(true) }, { onOpen(false) }, with(density) { BAR.toPx() }, guide = false)
            }
        }
    }
}

/** One after the other: the second one is of no use without the first. [seen] changes on every return to this page. */
@Composable
private fun Permissions(store: Store, allowed: Boolean, seen: Int) {
    val context = LocalContext.current
    val hears = remember(seen) { hearing(context) }
    if (!allowed) Ask(store, store.tr("حتى يطلع نوتشي فوق كل التطبيقات، بدو إذن «الظهور في الأعلى».", "To sit above every app, Notchi needs “appear on top”."),
        store.tr("اختار Flix Desk، وبعدها فعّل الإذن.", "Choose Flix Desk, then switch it on.")) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
    }
    else if (!hears && (NotchPage.MUSIC.on(store) || NotchPage.NOTES.on(store))) Ask(store,
        store.tr("حتى يعرض الموسيقى والإشعارات، بدو إذن «الوصول للإشعارات». اللي بينقرا بيضل على التلفون وما بينبعت لأي مكان.",
            "To show music and notifications it needs “notification access”. What it reads stays on the phone and is sent nowhere."),
        store.tr("فعّل الإذن لنوتشي، وبعدها ارجع لهون.", "Switch it on for Notchi, then come back.")) { askHearing(context) }
}

/** Why, the steps, the button, and the way out when Android has greyed out the switch, as it does for apps installed from a file. */
@Composable
fun Ask(store: Store, why: String, steps: String, onClick: () -> Unit) = Card(lit = true) {
    val context = LocalContext.current
    Text(why, fontSize = 17.sp, lineHeight = 26.sp)
    Spacer(Modifier.height(8.dp))
    Text(steps, fontSize = 17.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(10.dp))
    Chip(store.tr("السماح", "Allow"), true, onClick)
    Spacer(Modifier.height(6.dp))
    Soft(store.tr("إذا الزر هنيك رمادي: معلومات التطبيق، النقاط الثلاث، السماح بالإعدادات المحظورة.", "If the switch there is grey: app info, the three dots, allow restricted settings."),
        Modifier.clip(RoundedCornerShape(12.dp)).clickable { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }.heightIn(min = 48.dp).padding(vertical = 4.dp))
}

/** A switch for each page, and an arrow that brings it forward. */
@Composable
private fun PageRows(store: Store) {
    val g = LocalGlass.current
    val order = notchOrder(store)
    Card {
        Text(store.tr("الصفحات وترتيبها", "Pages and their order"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        order.forEachIndexed { i, page ->
            val on = page.on(store)
            val sub = when (page) {
                NotchPage.MUSIC -> store.tr("الغلاف والأزرار", "Cover and buttons")
                NotchPage.TIMER -> store.tr("مدد جاهزة أو على كيفك", "Quick times or your own")
                NotchPage.PRAYER -> store.tr("وقتها وقديش باقي", "Its time and what is left")
                NotchPage.BATTERY -> store.tr("النسبة وقديش باقي لتمتلي", "Percent and time to full")
                NotchPage.NOTES -> store.tr("افتحها أو امسحها", "Open or clear them")
                NotchPage.DHIKR -> store.tr("سبحة وأذكار بتطلع لحالها", "A counter, and adhkar that come up")
                NotchPage.TASKS -> store.tr("شو بدك تعمل اليوم", "What you want to do")
                NotchPage.WATER -> store.tr("كم كاسة شربت", "How much you drank")
                NotchPage.REMIND -> store.tr("بعد 10 دقايق، ساعة، أو بكرا", "In 10 minutes, an hour, or tomorrow")
                NotchPage.CALENDAR -> store.tr("الشهر، ميلادي وهجري", "The month, Gregorian and Hijri")
                NotchPage.WEATHER -> store.tr("هلق، والساعات والأيام الجاية", "Now, and the hours and days ahead")
                NotchPage.CONTROL -> store.tr("الصوت والسطوع والكشاف", "Volume, brightness, torch")
                NotchPage.SHELF -> store.tr("نصوص نسختها وبدك ياها", "Texts you copied and want to keep")
            }
            fun put(value: Boolean) = store.set("notch_page_$page", value)
            val forward = store.tr("قدّم", "Move up")
            fun ahead() = store.set("notch_order", order.toMutableList().apply { add(i - 1, removeAt(i)) }.joinToString(",") { it.name })
            // One stop for the screen reader: the row switches, and moving up is an action of it.
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).toggleable(on, role = Role.Switch, onValueChange = ::put)
                .semantics { if (i > 0) customActions = listOf(CustomAccessibilityAction(forward) { ahead(); true }) }, verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Mark(page.mark, if (on) g.gold else g.soft, 26.dp)
                    Column {
                        Text(store.tr(page.ar, page.en), fontSize = 18.sp)
                        Text(sub, color = g.soft, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
                if (i > 0) Box(Modifier.size(48.dp).clip(CircleShape).clearAndSetSemantics { }.clickable { ahead() }, Alignment.Center) { Mark("up", g.soft, 22.dp) }
                Spacer(Modifier.width(12.dp))
                Switch(on, null, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, uncheckedThumbColor = g.soft, uncheckedTrackColor = g.text.copy(alpha = 0.08f), uncheckedBorderColor = g.text.copy(alpha = 0.3f)))
            }
        }
    }
}
