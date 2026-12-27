package com.flix.deskmobile.ui

import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.animation.core.animateOffsetAsState
import android.view.HapticFeedbackConstants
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
import com.flix.deskmobile.R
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
        Note("a", store.tr("رسائل", "Messages"), null, store.tr("أحمد", "Ahmad"), store.tr("وصلت إلى البيت، أنتظرك على الغداء", "I am home, waiting for you for lunch"), System.currentTimeMillis() - 120_000),
        Note("b", store.tr("بريد", "Mail"), null, store.tr("فاتورة الشهر", "Monthly bill"), store.tr("الفاتورة جاهزة ومدفوعة", "Your bill is ready and paid"), System.currentTimeMillis() - 2_460_000),
        Note("c", store.tr("تقويم", "Calendar"), null, store.tr("موعد الطبيب", "Doctor"), store.tr("غدًا الساعة 10:30", "Tomorrow at 10:30"), System.currentTimeMillis() - 7_800_000),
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
    override fun stopAdhan() { state = state.copy(adhan = null) }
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
fun NotchSettings(store: Store, version: Int, go: (String) -> Unit) {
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
        // While a finger moves it, before that is kept.
        var moving by remember { mutableStateOf<Offset?>(null) }
        Preview(store, sample, open, part == 6, moving) { open = it }
        // One thing at a time, or the page would have no end.
        val parts = listOf(store.tr("الصفحات", "Pages"), store.tr("اللون والشفافية", "Colour, clearness"), store.tr("المكان", "Place"), store.tr("الأذان", "Adhan"), store.tr("الأذكار", "Adhkar"), store.tr("الشكل", "Look"), store.tr("وهو مغلق", "Closed"), store.tr("التنبيهات", "Messages"), store.tr("الماء والمؤقت", "Water, timer"), store.tr("الطقس", "Weather"))
        // The chosen one is always wholly in sight.
        val seat = remember { List(parts.size) { BringIntoViewRequester() } }
        LaunchedEffect(part) { seat[part].bringIntoView() }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { parts.forEachIndexed { i, name -> Box(Modifier.bringIntoViewRequester(seat[i])) { Chip(name, i == part) { part = i } } } }
        Box(Modifier.weight(1f).nestedScroll(scrolled).fade(8.dp, 0.dp)) { key(part) { Page {
            when (part) {
                0 -> {
                    Toggle(store.tr("تشغيل نوتشي", "Notchi on"), if (on && !allowed) store.tr("ينقصه إذن", "A permission is missing") else store.tr("زجاج حول الكاميرا، المس تحتها ليكبر", "Glass around the camera; touch just below it and it grows"), on) { store.set("notch_on", it) }
                    if (on) Permissions(store, allowed, seen)
                    PageRows(store)
                    if (on && allowed) Notice(store, seen)
                    if (Build.VERSION.SDK_INT >= 33) Line(store.tr("زر نوتشي في اللوحة السريعة", "Notchi in the quick panel"), null, { addNotchTile(context) }) { Text(store.tr("أضفه", "Add"), color = LocalGlass.current.accentText, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                }
                1 -> ColourPart(store) { open = it }
                2 -> PlacePart(store) { moving = it }
                3 -> AdhanPart(store, go)
                4 -> DhikrPart(store)
                5 -> LookPart(store, sample)
                6 -> ClosedPart(store)
                7 -> TellPart(store)
                8 -> DayPart(store)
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
    Toggle(store.tr("أذكار في نوتشي", "Adhkar in Notchi"), store.tr("ذكر قصير يظهر من وقت لآخر، بلا صوت", "A short dhikr now and then, without a sound"), on) { store.set("notch_dhikr", it) }
    if (!on) return
    if (!NotchPage.DHIKR.on(store)) Card { Soft(store.tr("صفحة الأذكار متوقفة من قسم «الصفحات»، لذلك لا يظهر شيء.", "The adhkar page is off under “Pages”, so nothing shows up.")) }
    Choice(store.tr("كل كم", "How often"), listOf(1 to store.tr("دقيقة", "1 minute"), 5 to store.tr("5 دقائق", "5 minutes"), 10 to store.tr("10 دقائق", "10 minutes"), 15 to store.tr("ربع ساعة", "15 minutes"), 30 to store.tr("نصف ساعة", "30 minutes"), 60 to store.tr("ساعة", "1 hour")), store.int("notch_dhikr_gap", 15)) { store.set("notch_dhikr_gap", it) }
    Part(store.tr("ماذا يظهر", "What comes up")) {
        val names = listOf("forgive" to store.tr("استغفار", "Forgiveness"), "praise" to store.tr("تسبيح وذكر", "Praise"), "salat" to store.tr("الصلاة على النبي ﷺ", "Blessings on the Prophet ﷺ"))
        val kinds = store.string("notch_dhikr_kinds", DHIKR.keys.joinToString(",")).split(',').filter { it.isNotEmpty() }.toSet()
        Chips(names, { it in kinds }) { k -> store.set("notch_dhikr_kinds", (if (k in kinds) kinds - k else kinds + k).joinToString(",")) }
        Spacer(Modifier.height(14.dp))
        Soft(store.tr("أذكار تكتبها أنت، واحد في كل سطر:", "Your own, one on each line:"))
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
    val edge = store.bool("notch_edge_on", true)
    Toggle(store.tr("الضوء المتحرك", "Moving light"), store.tr("ضوء على حافته عندما يأتي شيء جديد", "A light on its edge when something new comes"), edge) { store.set("notch_edge_on", it) }
    if (edge) Card {
        Text(store.tr("حركته", "How it moves"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(NOTCH_EDGES.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, { it == store.int("notch_edge", 0) }) { store.set("notch_edge", it) }
        Spacer(Modifier.height(14.dp))
        Text(store.tr("سرعته", "Speed"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(listOf(1 to store.tr("هادئ", "Calm"), 2 to store.tr("عادي", "Usual"), 3 to store.tr("سريع", "Fast")), { it == store.int("notch_edge_speed", 2) }) { store.set("notch_edge_speed", it) }
        Spacer(Modifier.height(14.dp))
        Text(store.tr("مع الموسيقى", "With music"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(listOf(0 to store.tr("لا", "No"), 1 to store.tr("أول الأغنية", "When a song starts"), 2 to store.tr("طول الأغنية", "All the time")), { it == store.int("notch_edge_music", 1) }) { store.set("notch_edge_music", it) }
        if (store.int("notch_edge_music", 1) == 2) { Spacer(Modifier.height(6.dp)); Soft(store.tr("طول الأغنية يستهلك من البطارية أكثر قليلًا.", "All the time takes a little more of the battery.")) }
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
    Choice(store.tr("ماذا يظهر وهو مغلق", "What shows while closed"), listOf(NOTHING to store.tr("لا شيء", "Nothing"), EYES to store.tr("عيون", "Eyes"), FACTS to store.tr("معلومات", "Facts")), rests) { store.set("notch_closed", it) }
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
        Card { Soft(store.tr("يرمش وينظر حوله، وفي الليل ينعس.", "It blinks and looks about, and at night it gets sleepy.")) }
    }
    if (rests == FACTS) {
        val all = NOTCH_FACTS.map { it.key to store.tr(it.value.first, it.value.second) }
        Choice(store.tr("على اليمين", "On the left"), all, fact(store, true)) { store.set("notch_fact_a", it) }
        Choice(store.tr("على اليسار", "On the right"), all, fact(store, false)) { store.set("notch_fact_b", it) }
    }
    if (rests != NOTHING) Card { Soft(store.tr("يصير أعرض قليلًا حول الكاميرا. إذا أردته ضيقًا اختر «لا شيء».", "It gets a little wider around the camera. For the slim one choose “Nothing”.")) }
}

@Composable
private fun TellPart(store: Store) {
    val calm = store.bool("notch_calm", false)
    Toggle(store.tr("الوضع الهادئ", "Calm mode"), store.tr("لا يقول شيئًا من نفسه، إلا الصلاة والمؤقت والتذكيرات", "It says nothing by itself but prayers, timers and reminders"), calm) { store.set("notch_calm", it) }
    if (!calm) listOf(
        Triple("notes", store.tr("إشعارات التطبيقات", "Notifications of apps"), store.tr("المهمة منها فقط", "Only the important ones")), Triple("songs", store.tr("أغنية جديدة", "A new song"), null),
        Triple("charge", store.tr("الشاحن", "Charger"), null), Triple("headset", store.tr("اتصال السماعة أو انفصالها", "Earphones come or go"), null),
    ).forEach { (key, name, sub) -> Toggle(name, sub, store.bool("notch_tell_$key", true)) { store.set("notch_tell_$key", it) } }
    Choice(store.tr("كم تبقى الرسالة", "How long a message stays"), listOf(3, 5, 7, 10).map { it to store.tr(if (it <= 10) "$it ثوانٍ" else "$it ثانية", "$it seconds") }, store.int("notch_seconds", 5)) { store.set("notch_seconds", it) }
}

@Composable
private fun DayPart(store: Store) {
    val context = LocalContext.current
    fun water(key: String, value: Int) { store.set(key, value); Everyday.schedule(context) }
    fun hour(h: Int) = store.clock(java.time.LocalDate.now().atTime(h, 0).atZone(java.time.ZoneId.systemDefault()))
    Part(store.tr("الماء", "Water"), store.tr("هدفك في اليوم", "Your goal for the day")) {
        Chips(listOf(1500, 2000, 2500, 3000).map { it to store.tr("${it / 1000.0} لتر", "${it / 1000.0} l").replace(".0", "") }, { it == store.int("water_goal", 2000) }) { water("water_goal", it) }
        Spacer(Modifier.height(14.dp))
        Soft(store.tr("الكأس", "One glass"))
        Spacer(Modifier.height(6.dp))
        Chips(listOf(150, 200, 250, 330, 500).map { it to store.tr("$it مل", "$it ml") }, { it == store.int("water_glass", 250) }) { water("water_glass", it) }
        Spacer(Modifier.height(14.dp))
        Soft(store.tr("ذكّرني كل", "Remind me every"))
        Spacer(Modifier.height(6.dp))
        val every = store.int("water_every", 0)
        Chips(listOf(0 to store.tr("بدون", "Never"), 60 to store.tr("ساعة", "1 hour"), 90 to store.tr("ساعة ونصف", "1½ hours"), 120 to store.tr("ساعتان", "2 hours")), { it == every }) { if (it > 0 && every == 0) store.prefs.edit().putLong("water_at", System.currentTimeMillis()).apply(); water("water_every", it) }
    }
    if (store.int("water_every", 0) > 0) Card {
        Stepper(store.tr("من الساعة", "From"), store.int("water_from", 9), hour(store.int("water_from", 9)), range = 5..14) { water("water_from", it) }
        Spacer(Modifier.height(8.dp))
        Stepper(store.tr("حتى الساعة", "Until"), store.int("water_to", 21), hour(store.int("water_to", 21)), range = 15..23) { water("water_to", it) }
    }
    Part(store.tr("مؤقت التركيز", "Focus timer"), store.tr("تركيز ثم راحة بالتتابع، من صفحة المؤقت", "Focus and breaks in turn, from the timer's page")) {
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
    Choice(store.tr("أول يوم في الأسبوع", "First day of the week"), listOf(0 to store.tr("تلقائي", "Automatic"), 1 to store.tr("السبت", "Saturday"), 2 to store.tr("الأحد", "Sunday"), 3 to store.tr("الاثنين", "Monday")), store.int("calendar_week", 0)) { store.set("calendar_week", it) }
}

/** The real Notchi on a drawn phone. Below it, what it greets can be tried. */
@Composable
private fun Preview(store: Store, sample: Sample, open: Boolean, rests: Boolean, moving: Offset?, onOpen: (Boolean) -> Unit) {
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
                val seat = with(density) { moved(hole, (moving?.x ?: store.int("notch_dx", 0).toFloat()).dp.toPx(), (moving?.y ?: store.int("notch_dy", 0).toFloat()).dp.toPx(), this.density, (hole.x * 2).toInt(), 3000) }
                Notch(store, stage.state, stage.event, open, density.raised(seat), stage, { onOpen(true) }, { onOpen(false) }, with(density) { BAR.toPx() }, guide = false)
            }
        }
    }
}

/** One after the other: the second one is of no use without the first. [seen] changes on every return to this page. */
@Composable
private fun Permissions(store: Store, allowed: Boolean, seen: Int) {
    val context = LocalContext.current
    val hears = remember(seen) { hearing(context) }
    if (!allowed) Ask(store, store.tr("ليظهر نوتشي فوق كل التطبيقات يحتاج إلى إذن «الظهور في الأعلى».", "To sit above every app, Notchi needs “appear on top”."),
        store.tr("اختر «${context.getString(R.string.app_name)}»، ثم فعّل الإذن.", "Choose ${context.getString(R.string.app_name)} (Awwab), then switch it on.")) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
    }
    else if (!hears && (NotchPage.MUSIC.on(store) || NotchPage.NOTES.on(store))) Ask(store,
        store.tr("ليعرض الموسيقى والإشعارات يحتاج إلى إذن «الوصول للإشعارات». ما يُقرأ يبقى على الهاتف ولا يُرسل إلى أي مكان.",
            "To show music and notifications it needs “notification access”. What it reads stays on the phone and is sent nowhere."),
        store.tr("فعّل الإذن لنوتشي، ثم عد إلى هنا.", "Switch it on for Notchi, then come back.")) { askHearing(context) }
}

/** The line in the status bar that Android asks for: why it is there, and the two ways to be rid of it. With the access to notifications there is none. */
@Composable
fun Notice(store: Store, seen: Int) {
    val context = LocalContext.current
    if (remember(seen) { hearing(context) }) return
    Card {
        Text(store.tr("إشعار «يعملان» في الأعلى", "The “are on” notice"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Soft(store.tr("يفرضه أندرويد على كل تطبيق يبقى على الشاشة. يختفي وحده إذا منحت نوتشي إذن «الوصول للإشعارات»، أو أوقفه أنت من إعدادات الهاتف.",
            "Android demands it from every app that stays on the screen. It goes by itself once Notchi has “notification access”, or you switch it off in the phone's settings."))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(store.tr("منح الإذن", "Give access"), true) { askHearing(context) }
            Chip(store.tr("إيقافه من الهاتف", "Phone settings"), false) {
                context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, "notch"))
            }
        }
    }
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
    Soft(store.tr("إذا كان الزر هناك رماديًا: معلومات التطبيق، النقاط الثلاث، السماح بالإعدادات المحظورة.", "If the switch there is grey: app info, the three dots, allow restricted settings."),
        Modifier.clip(RoundedCornerShape(12.dp)).clickable { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }.heightIn(min = 48.dp).padding(vertical = 4.dp))
}

/** Which pages there are and in what order: a tile each. A tap switches one, held for a moment it can be carried to another place. */
@Composable
private fun PageRows(store: Store) {
    val g = LocalGlass.current
    val view = LocalView.current
    val kept = notchOrder(store)
    var order by remember(kept) { mutableStateOf(kept) }
    var held by remember { mutableStateOf<NotchPage?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val english = store.english
    fun put(page: NotchPage) = store.set("notch_page_$page", !page.on(store))
    Card {
        Text(store.tr("الصفحات وترتيبها", "Pages and their order"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Soft(store.tr("المسها لتشغيلها أو إيقافها. اضغط مطوّلًا واسحبها إلى مكانها.", "Tap one to switch it. Hold one and drag it to its place."))
        Spacer(Modifier.height(12.dp))
        val usual = LocalViewConfiguration.current
        // Half a second would feel stuck; this still lets the page scroll.
        val quick = remember(usual) { object : ViewConfiguration by usual { override val longPressTimeoutMillis = 230L } }
        CompositionLocalProvider(LocalViewConfiguration provides quick) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val across = 4
                val w = constraints.maxWidth / across.toFloat()
                val h = with(LocalDensity.current) { 88.dp.toPx() * fontScale.coerceIn(1f, 1.4f) }
                val rows = (order.size + across - 1) / across
                fun slot(i: Int) = Offset(w * (i % across).let { if (english) it else across - 1 - it }, h * (i / across))
                fun at(o: Offset): Int = (o.y / h).toInt().coerceIn(0, rows - 1) * across + (o.x / w).toInt().coerceIn(0, across - 1).let { if (english) it else across - 1 - it }
                var carried by remember { mutableStateOf(false) }
                val now by rememberUpdatedState(order)
                Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { (h * rows).toDp() })
                    .pointerInput(english) {
                        detectDragGesturesAfterLongPress({ o ->
                            now.getOrNull(at(o))?.let { held = it; finger = o; carried = true; view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                        }, { held = null; store.set("notch_order", now.joinToString(",") { it.name }) }, { held = null; order = kept }) { change, by ->
                            change.consume()
                            finger += by
                            val page = held ?: return@detectDragGesturesAfterLongPress
                            val to = at(finger).coerceAtMost(now.lastIndex)
                            if (now.indexOf(page) != to) { order = now.toMutableList().apply { remove(page); add(to, page) }; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                        }
                    }
                    .pointerInput(english) { detectTapGestures(onPress = { carried = false }) { o -> if (!carried) now.getOrNull(at(o))?.let(::put) } }, AbsoluteAlignment.TopLeft) {
                    order.forEachIndexed { i, page -> key(page) {
                        val on = page.on(store)
                        val up = held == page
                        val place by animateOffsetAsState(slot(i), spring(0.8f, 500f), label = "place")
                        val name = store.tr(page.ar, page.en)
                        val (before, after) = store.tr("تقديم", "Move forward") to store.tr("تأخير", "Move back")
                        fun move(by: Int) = store.set("notch_order", order.toMutableList().apply { add(i + by, removeAt(i)) }.joinToString(",") { it.name })
                        Column(Modifier.zIndex(if (up) 1f else 0f).absoluteOffset { (if (up) finger - Offset(w / 2, h / 2) else place).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                            .size(with(LocalDensity.current) { w.toDp() }, with(LocalDensity.current) { h.toDp() }).padding(4.dp)
                            .graphicsLayer { val z = if (up) 1.08f else 1f; scaleX = z; scaleY = z; alpha = if (on || up) 1f else 0.5f }
                            .then(if (up) Modifier.clip(RoundedCornerShape(18.dp)).background(g.ground) else Modifier).glass(g, 18, lit = on)
                            .semantics(mergeDescendants = true) {
                                role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on); onClick { put(page); true }
                                customActions = listOfNotNull(CustomAccessibilityAction(before) { move(-1); true }.takeIf { i > 0 }, CustomAccessibilityAction(after) { move(1); true }.takeIf { i < order.lastIndex })
                            }.padding(horizontal = 4.dp),
                            Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                            Mark(page.mark, if (on) g.gold else g.soft, 25.dp)
                            Text(name, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 2, textAlign = TextAlign.Center)
                        }
                    } }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Soft(store.tr("وفي نوتشي نفسه أيضًا: افتحه، واضغط مطوّلًا على رمز صفحة واسحبه.", "In Notchi too: open it, hold a page's symbol and drag it."))
    }
}

/** The glass itself: its colour and how much is seen through it. */
@Composable
private fun ColourPart(store: Store, onOpen: (Boolean) -> Unit) {
    val style = store.int("notch_style", 0)
    val body = store.int("notch_body", 0)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(store.tr("لون نوتشي", "Notchi's colour"), Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Chip(store.tr("مثل الشكل", "As the style"), body == 0) { store.set("notch_body", 0) }
        }
        Spacer(Modifier.height(12.dp))
        Colors(store, body) { store.set("notch_body", it) }
    }
    @Composable fun Clear(open: Boolean, title: (Int) -> String, note: String) = Card {
        val least = if (open) NOTCH_LEAST_OPEN else NOTCH_LEAST
        val kept = 100f - notchAlpha(store, style, open)
        var clear by remember(kept, style) { mutableFloatStateOf(kept) }
        Text(title(clear.toInt()), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Slider(clear, { clear = it; onOpen(open) }, valueRange = 0f..(100f - least), onValueChangeFinished = { store.set(notchAlphaKey(style, open), 100 - clear.toInt()) })
        Soft(note)
    }
    Clear(false, { store.tr("الشفافية وهو مغلق: $it%", "Transparency while closed: $it%") }, store.tr("كلما زادت ظهر ما خلفه أكثر.", "The more, the more is seen through it."))
    Clear(true, { store.tr("الشفافية وهو مفتوح: $it%", "Transparency while open: $it%") }, store.tr("الكلام فوقه، فلا تزدها كثيرًا.", "There is writing on it, so not too much."))
    if (style != NOTCH_GOLD) Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(store.tr("لون الأزرار والعلامات", "Buttons and marks"), Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Chip(store.tr("لون التطبيق", "The app's colour"), !store.prefs.contains("notch_color")) { store.prefs.edit().remove("notch_color").apply() }
        }
        Spacer(Modifier.height(12.dp))
        Colors(store, store.int("notch_color", store.int("accent", ACCENT.toInt()))) { store.set("notch_color", it) }
    }
    Chip(store.tr("إعادة الألوان كما كانت", "Back to the usual colours"), false) {
        store.prefs.edit().apply { listOf("notch_body", "notch_color").forEach(::remove); for (k in 0..3) for (o in listOf(true, false)) remove(notchAlphaKey(k, o)) }.apply()
    }
}

/** For phones whose camera sits elsewhere, or that do not say where it is, and for whoever wants it larger. */
@Composable
private fun PlacePart(store: Store, onMove: (Offset?) -> Unit) {
    val g = LocalGlass.current
    val view = LocalView.current
    val density = LocalDensity.current
    val dx = store.int("notch_dx", 0)
    val dy = store.int("notch_dy", 0)
    val wide = store.int("notch_wide", 0)
    val tall = store.int("notch_tall", 0)
    val real = remember { runCatching { Place.of(view.context) }.getOrNull() }
    // As far as it can go on this screen, in dp.
    val side = real?.let { (it.width / 2 / density.density - 40).toInt() } ?: 150
    fun put(x: Int, y: Int) = store.prefs.edit().putInt("notch_dx", x.coerceIn(-side, side)).putInt("notch_dy", y.coerceIn(-20, 160)).apply()
    Card {
        Text(store.tr("تحريكه", "Move it"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Soft(if (real?.real == true) store.tr("وجد نوتشي الكاميرا وحده. لتغيير مكانه اسحب في المربع، وسيتحرك الشكل في الأعلى معك.", "Notchi found the camera by itself. To move it, drag inside the box; the picture above follows.")
            else store.tr("لا يخبرنا هذا الهاتف أين الكاميرا. اسحب في المربع حتى يصير نوتشي حولها.", "This phone does not say where its camera is. Drag inside the box until Notchi sits around it."))
        Spacer(Modifier.height(12.dp))
        var at by remember(dx, dy) { mutableStateOf(Offset(dx.toFloat(), dy.toFloat())) }
        val now by rememberUpdatedState(at)
        Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp)).background(g.text.copy(alpha = 0.06f)).border(1.dp, g.text.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
            .pointerInput(side) {
                detectDragGestures(onDragEnd = { put(now.x.roundToInt(), now.y.roundToInt()); onMove(null) }, onDragCancel = { onMove(null) }) { change, by ->
                    change.consume()
                    at = Offset((now.x + by.x / density.density).coerceIn(-side.toFloat(), side.toFloat()), (now.y + by.y / density.density).coerceIn(-20f, 160f))
                    onMove(at)
                }
            }, Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Canvas(Modifier.size(40.dp)) {
                    for (k in 0..3) rotate(k * 90f) {
                        drawLine(g.gold, Offset(center.x, center.y - 6.dp.toPx()), Offset(center.x, 3.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                        drawPath(Path().apply { moveTo(center.x - 5.dp.toPx(), 8.dp.toPx()); lineTo(center.x, 2.dp.toPx()); lineTo(center.x + 5.dp.toPx(), 8.dp.toPx()) }, g.gold, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                Soft(store.tr("اسحب هنا بأي اتجاه", "Drag here in any direction"))
            }
        }
        Spacer(Modifier.height(12.dp))
        // Left and right as on the screen, whatever the language.
        Stepper(store.tr("يمين ويسار", "Sideways"), dx, "$dx", 1, -side..side) { put(it, dy) }
        Spacer(Modifier.height(6.dp))
        Stepper(store.tr("أعلى وأسفل", "Up and down"), dy, "$dy", 1, -20..160) { put(dx, it) }
    }
    Card {
        Text(store.tr("حجمه وهو مغلق", "Its size while closed"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Soft(store.tr("للكاميرات الكبيرة والصغيرة. الشكل في الأعلى يتغيّر معك.", "For large and small cameras. The shape above follows."))
        Spacer(Modifier.height(10.dp))
        Extent(store, "notch_wide", store.tr("العرض", "Width"), wide, -12..90)
        Spacer(Modifier.height(8.dp))
        Extent(store, "notch_tall", store.tr("الطول", "Height"), tall, -10..60)
    }
    if (dx != 0 || dy != 0 || wide != 0 || tall != 0) Chip(store.tr("إعادته حول الكاميرا", "Back around the camera"), false) { store.prefs.edit().remove("notch_dx").remove("notch_dy").remove("notch_wide").remove("notch_tall").apply() }
}

/** A bar for one of its two measures, as so much more or less than what fits the camera by itself; the buttons are for the last bit. */
@Composable
private fun Extent(store: Store, key: String, name: String, value: Int, range: IntRange) {
    Stepper(name, value, if (value == 0) store.tr("تلقائي", "Auto") else "\u200e${if (value > 0) "+" else ""}$value", 1, range) { store.set(key, it) }
    Slider(value.toFloat(), { v -> v.roundToInt().let { if (abs(it) <= 1) 0 else it }.let { if (it != value) store.set(key, it) } }, Modifier.semantics { contentDescription = name }, valueRange = range.first.toFloat()..range.last.toFloat())
}

/** All that has to do with prayers. The adhan's own voice and alerts stay on its page. */
@Composable
private fun AdhanPart(store: Store, go: (String) -> Unit) {
    val on = NotchPage.PRAYER.on(store)
    Toggle(store.tr("الصلاة في نوتشي", "Prayers in Notchi"), store.tr("صفحة الصلاة القادمة، والعد التنازلي، والتنبيه", "The next prayer's page, the countdown and the alert"), on) { store.set("notch_page_PRAYER", it) }
    if (on) {
        Card {
            Text(store.tr("لأي صلوات", "For which prayers"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            val five = com.flix.deskmobile.prayer.Prayer.entries - com.flix.deskmobile.prayer.Prayer.SUNRISE
            Chips(five.map { it to store.label(it) }, { notchPrayer(store, it) }) { p -> store.set("notch_prayers", five.filter { notchPrayer(store, it) != (it == p) }.joinToString(",") { it.name }) }
        }
        Toggle(store.tr("عند دخول وقت الصلاة", "When the time has come"), store.tr("يكبر ويقول «حان وقت صلاة…» ومعه زر لإيقاف الأذان", "It grows and says so, with a button to stop the adhan"), store.bool("notch_adhan", true)) { store.set("notch_adhan", it) }
        val ahead = store.int("notch_prayer_ahead", -1)
        Choice(store.tr("يذكّرك قبلها", "Reminds you before"), listOf(-1 to store.tr("مثل إعدادات الأذان", "As the adhan's reminder"), 0 to store.tr("لا", "No")) + listOf(5, 10, 15, 20, 30).map { it to minutesText(store, it.toLong()) }, ahead) { store.set("notch_prayer_ahead", it) }
        val near = store.int("notch_prayer_near", 30)
        Choice(store.tr("إظهار الصلاة وهو مغلق قبلها بـ", "Shows the prayer while closed"), listOf(0 to store.tr("أبدًا", "Never")) + listOf(10, 15, 30, 45, 60, 120).map { it to if (it < 60) minutesText(store, it.toLong()) else if (it == 60) store.tr("ساعة", "1 hour") else store.tr("ساعتان", "2 hours") }, near) { store.set("notch_prayer_near", it) }
        if (near > 0) Choice(store.tr("ماذا يكتب", "What it writes"), listOf(false to store.tr("كم بقي", "Time left"), true to store.tr("ساعة الأذان", "Its time")), store.bool("notch_prayer_clock", false)) { store.set("notch_prayer_clock", it) }
    }
    Line(store.tr("صوت الأذان وشاشته وتنبيهاته", "The adhan's voice, screen and alerts"), null, { go("adhan") }) { Glyph("ADHAN", LocalGlass.current.gold, 26.dp) }
}
