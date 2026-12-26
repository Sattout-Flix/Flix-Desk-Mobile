package com.flix.deskmobile.ui

import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Store
import com.flix.deskmobile.notch.*
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------- Shared ----------

/** A line to write on, and the button that takes it. */
@Composable
private fun Entry(hint: String, label: String, name: String = "plus", onDone: (String) -> Unit) {
    val g = LocalGlass.current
    var text by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun take() { if (text.isNotBlank()) { onDone(text); text = "" } else focus.clearFocus() }
    Row(Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(g.text.copy(alpha = 0.09f)).border(1.dp, g.text.copy(alpha = 0.14f), CircleShape).padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(text, { text = it.take(200) }, Modifier.weight(1f).semantics { contentDescription = hint }, singleLine = true, textStyle = TextStyle(color = g.text, fontSize = 17.sp), cursorBrush = SolidColor(g.accentText),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { take() })) { field ->
            Box(contentAlignment = Alignment.CenterStart) { if (text.isEmpty()) Text(hint, color = g.soft, fontSize = 17.sp, maxLines = 1); field() }
        }
        Box(Modifier.size(50.dp).padding(4.dp).clip(CircleShape).background(if (text.isBlank()) SolidColor(Color.Transparent) else SolidColor(g.accent)).clickable(onClickLabel = label) { take() }.semantics { contentDescription = label }, Alignment.Center) {
            Mark(name, if (text.isBlank()) g.soft else g.onAccent, 20.dp)
        }
    }
}

/** One of several things in a list, with the button that takes it away. */
@Composable
private fun Item(modifier: Modifier, away: String, onAway: () -> Unit, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(18.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(if (g.dark) g.text.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.70f)).border(1.dp, if (g.dark) g.text.copy(alpha = 0.09f) else Color(0xFF7A5510).copy(alpha = 0.16f), shape)
        .semantics { customActions = listOf(CustomAccessibilityAction(away) { onAway(); true }) }.clickable(onClick = onClick).heightIn(min = 52.dp).padding(start = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        content()
        Box(Modifier.size(48.dp).clip(CircleShape).clearAndSetSemantics { }.clickable(onClick = onAway), Alignment.Center) { Mark("close", g.soft, 17.dp) }
    }
}

/** A small button with words, for one of several. */
@Composable
private fun Pill(text: String, on: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val g = LocalGlass.current
    Box(modifier.heightIn(min = 44.dp).clip(CircleShape).background(if (on) g.accent.copy(alpha = 0.26f) else g.text.copy(alpha = 0.09f)).border(1.dp, if (on) g.accentText.copy(alpha = 0.7f) else g.text.copy(alpha = 0.12f), CircleShape)
        .clickable(onClick = onClick).padding(horizontal = 6.dp), Alignment.Center) { Text(text, color = if (on) g.accentText else g.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
}

// ---------- Adhkar ----------

@Composable
fun DhikrPage(store: Store, onOpen: (String) -> Unit) {
    settingsVersion(store)
    val g = LocalGlass.current
    val fine = LocalSkin.current.fine
    val view = LocalView.current
    val which = store.int("tasbih_word", 0).coerceIn(TASBIH.indices)
    val count = store.int("tasbih_count", 0)
    val goal = store.int("tasbih_goal", 33)
    val round = if (count == 0) 0 else (count - 1) % goal + 1
    val part by animateFloatAsState(round / goal.toFloat(), spring(0.9f, 500f), label = "beads")
    fun step(by: Int) { store.set("tasbih_word", (which + by).mod(TASBIH.size)); store.set("tasbih_count", 0) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            val label = store.tr("عدّ: ${TASBIH[which]}، $round من $goal", "Count: ${TASBIH[which]}, $round of $goal")
            Box(Modifier.size(132.dp).clip(CircleShape).background(Brush.radialGradient(listOf(fine.copy(alpha = 0.20f), fine.copy(alpha = 0.06f)))).clickable {
                val n = count + 1
                view.performHapticFeedback(if (n % goal == 0) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
                store.set("tasbih_count", n)
            }.clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { store.set("tasbih_count", count + 1); true } }, Alignment.Center) {
                Ring(part, fine, 132.dp, 7.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$round", fontSize = 42.sp, lineHeight = 46.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    Text(store.tr("من $goal", "of $goal"), color = g.soft, fontSize = 15.sp, maxLines = 1)
                }
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().heightIn(min = 66.dp), Alignment.Center) { Text(TASBIH[which], fontSize = 23.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // They point to where the reading goes: on is to the left in Arabic.
                    val (on, back) = if (store.english) "right" to "left" else "left" to "right"
                    Press(back, store.tr("اللي قبله", "Previous"), 48.dp) { step(-1) }
                    Press("again", store.tr("من الصفر", "From zero"), 48.dp, on = count > 0) { store.set("tasbih_count", 0) }
                    Press(on, store.tr("اللي بعده", "Next"), 48.dp) { step(1) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            // The one whose time it is stands out.
            val early = LocalTime.now().hour in 4..11
            Key(store.tr("أذكار الصباح", "Morning"), early, Modifier.weight(1f)) { onOpen("adhkar_morning") }
            Key(store.tr("أذكار المساء", "Evening"), !early, Modifier.weight(1f)) { onOpen("adhkar_evening") }
        }
    }
}

// ---------- Tasks ----------

@Composable
fun TasksPage(store: Store, tallest: Dp) {
    settingsVersion(store)
    val g = LocalGlass.current
    val all = Everyday.tasks(store)
    val open = all.count { !it.done }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Head("tasks", store.tr("المهام", "Tasks"), if (all.isEmpty()) "" else if (open == 0) store.tr("خلّصتهم كلهم", "All done") else store.tr("باقي $open", "$open left")) {
            if (all.any { it.done }) Text(store.tr("امسح المنجز", "Clear done"), Modifier.clip(CircleShape).clickable { Everyday.clearDone(store) }.padding(horizontal = 8.dp, vertical = 6.dp), color = g.accentText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Entry(store.tr("مهمة جديدة", "New task"), store.tr("أضف", "Add")) { Everyday.addTask(store, it) }
        if (all.isEmpty()) Text(store.tr("اكتب شغلة بدك ياها، والمسها لما تخلص.", "Write something you want to do, and touch it when it is done."), Modifier.fillMaxWidth().padding(vertical = 14.dp), color = g.soft, fontSize = 15.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
        else LazyColumn(Modifier.fillMaxWidth().heightIn(max = tallest - 60.dp).clip(RoundedCornerShape(18.dp)), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(all, { it.id }) { t ->
                Item(Modifier.animateItem().semantics(true) { toggleableState = androidx.compose.ui.state.ToggleableState(t.done) }, store.tr("احذف", "Delete"), { Everyday.removeTask(store, t.id) }, { Everyday.tick(store, t.id) }) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(if (t.done) g.good.copy(alpha = 0.9f) else Color.Transparent).border(2.dp, if (t.done) Color.Transparent else g.soft, CircleShape), Alignment.Center) { if (t.done) Mark("check", if (g.dark) Color(0xFF0A1A10) else Color.White, 18.dp) }
                    Text(t.text, Modifier.weight(1f).padding(vertical = 9.dp), color = if (t.done) g.soft else g.text, fontSize = 17.sp, lineHeight = 24.sp, textDecoration = if (t.done) TextDecoration.LineThrough else null, maxLines = 3)
                }
            }
        }
    }
}

// ---------- Water ----------

private val SEA = listOf(Color(0xFF8FD8FF), Color(0xFF3FA9F0), Color(0xFF1D74C9))

@Composable
fun WaterPage(store: Store) {
    settingsVersion(store)
    val g = LocalGlass.current
    val view = LocalView.current
    val drunk = Everyday.drunk(store)
    val goal = Everyday.goal(store)
    val glass = Everyday.glass(store)
    val level by animateFloatAsState((drunk / goal.toFloat()).coerceIn(0f, 1f), spring(0.65f, 90f), label = "water")
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        val label = store.tr("شربت $drunk من $goal مليلتر", "$drunk of $goal millilitres")
        Canvas(Modifier.size(104.dp, 140.dp).semantics { contentDescription = label }) {
            val line = 2.6.dp.toPx()
            val (w, h) = size.width to size.height
            fun cup(inset: Float) = Path().apply {
                moveTo(inset, inset); lineTo(w * 0.13f + inset, h - 16.dp.toPx() - inset)
                quadraticTo(w * 0.15f + inset, h - inset, w * 0.30f, h - inset); lineTo(w * 0.70f, h - inset)
                quadraticTo(w * 0.85f - inset, h - inset, w * 0.87f - inset, h - 16.dp.toPx() - inset); lineTo(w - inset, inset); close()
            }
            drawPath(cup(line), Brush.verticalGradient(listOf(g.text.copy(alpha = 0.05f), g.text.copy(alpha = 0.13f))))
            if (level > 0.005f) clipPath(cup(line + 3.dp.toPx())) {
                val top = h - 6.dp.toPx() - (h - 22.dp.toPx()) * level
                val sea = Path().apply {
                    moveTo(0f, top)
                    for (i in 0..20) lineTo(w * i / 20, top + sin(i / 20f * 2 * PI + 0.6).toFloat() * 3.dp.toPx())
                    lineTo(w, h); lineTo(0f, h); close()
                }
                drawPath(sea, Brush.verticalGradient(SEA, top, h))
                drawCircle(Color.White.copy(alpha = 0.45f), 2.4.dp.toPx(), Offset(w * 0.34f, top + (h - top) * 0.45f))
                drawCircle(Color.White.copy(alpha = 0.35f), 1.7.dp.toPx(), Offset(w * 0.62f, top + (h - top) * 0.66f))
            }
            drawPath(cup(line / 2), g.text.copy(alpha = 0.45f), style = Stroke(line, join = StrokeJoin.Round))
            drawLine(Color.White.copy(alpha = 0.30f), Offset(w * 0.20f, h * 0.14f), Offset(w * 0.27f, h * 0.72f), 4.dp.toPx(), StrokeCap.Round)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text("$drunk", fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(if (drunk >= goal) store.tr("وصلت لهدفك، صحتين", "You made it") else store.tr("من $goal مل", "of $goal ml"), color = if (drunk >= goal) g.good else g.soft, fontSize = 16.sp, fontWeight = if (drunk >= goal) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Key(store.tr("شربت $glass", "+ $glass"), true, Modifier.weight(1f).semantics { contentDescription = store.tr("شربت $glass مليلتر", "Drank $glass millilitres") }) { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); Everyday.drink(store, glass) }
                Press("minus", store.tr("رجّع كاسة", "Take one back"), 48.dp, on = drunk > 0) { Everyday.drink(store, -glass) }
            }
        }
    }
}

// ---------- Reminders ----------

@Composable
fun RemindPage(store: Store, tallest: Dp) {
    settingsVersion(store)
    val g = LocalGlass.current
    val all = Everyday.reminders(store)
    var text by remember { mutableStateOf("") }
    var again by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun after(minutes: Int) { Everyday.remind(store, text, System.currentTimeMillis() + minutes * 60_000L, if (again) minutes else 0); text = ""; again = false; focus.clearFocus() }
    val every = 24 * 60
    fun morning() {
        val at = LocalDate.now().plusDays(1).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        Everyday.remind(store, text, at, if (again) every else 0); text = ""; again = false; focus.clearFocus()
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Head("alarm", store.tr("ذكّرني", "Remind me"), store.tr("اكتب، واختار بعد قديش", "Write, then choose when"))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(50.dp).clip(CircleShape).background(g.text.copy(alpha = 0.09f)).border(1.dp, g.text.copy(alpha = 0.14f), CircleShape).padding(horizontal = 18.dp), Alignment.CenterStart) {
                if (text.isEmpty()) Text(store.tr("بشو ذكّرك؟", "About what?"), color = g.soft, fontSize = 17.sp, maxLines = 1)
                BasicTextField(text, { text = it.take(120) }, Modifier.fillMaxWidth().semantics { contentDescription = store.tr("بشو ذكّرك؟", "About what?") }, singleLine = true, textStyle = TextStyle(color = g.text, fontSize = 17.sp), cursorBrush = SolidColor(g.accentText),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
            }
            Pill(store.tr("بيتكرر", "Repeat"), again, Modifier.width(84.dp)) { again = !again }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            listOf(10 to store.tr("10 د", "10 m"), 30 to store.tr("30 د", "30 m"), 60 to store.tr("ساعة", "1 h"), 120 to store.tr("ساعتين", "2 h")).forEach { (n, name) -> Pill(name, false, Modifier.weight(1f)) { after(n) } }
            Pill(store.tr("بكرا 9", "At 9"), false, Modifier.weight(1.15f)) { morning() }
        }
        if (all.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().heightIn(max = tallest - 120.dp).clip(RoundedCornerShape(18.dp)), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(all, { it.id }) { r ->
                Item(Modifier.animateItem(), store.tr("احذف", "Delete"), { Everyday.forget(store, r.id) }, { }) {
                    Mark(if (r.every > 0) "again" else "alarm", g.accentText, 21.dp)
                    Cut(r.text.ifBlank { store.tr("تذكير", "Reminder") }, 17, Modifier.weight(1f))
                    Text(whenOf(store, r.at), color = g.soft, fontSize = 15.sp, maxLines = 1)
                }
            }
        }
    }
}

private fun whenOf(store: Store, at: Long): String {
    val time = java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    val clock = store.clock(time)
    return when (time.toLocalDate()) { LocalDate.now() -> clock; LocalDate.now().plusDays(1) -> store.tr("بكرا $clock", "tomorrow $clock"); else -> "${time.dayOfMonth}/${time.monthValue} $clock" }
}

// ---------- Calendar ----------

private val HIJRI = listOf("محرّم" to "Muharram", "صفر" to "Safar", "ربيع الأول" to "Rabi I", "ربيع الآخر" to "Rabi II", "جمادى الأولى" to "Jumada I", "جمادى الآخرة" to "Jumada II",
    "رجب" to "Rajab", "شعبان" to "Shaban", "رمضان" to "Ramadan", "شوّال" to "Shawwal", "ذو القعدة" to "Dhu al-Qadah", "ذو الحجة" to "Dhu al-Hijjah")

@Composable
fun CalendarPage(store: Store) {
    val g = LocalGlass.current
    val today = store.today()
    var ahead by remember { mutableIntStateOf(0) }
    val shift = store.int("hijri_shift", 0).toLong()
    val first = today.withDayOfMonth(1).plusMonths(ahead.toLong())
    val start = when (store.int("calendar_week", 0)) { 1 -> DayOfWeek.SATURDAY; 2 -> DayOfWeek.SUNDAY; 3 -> DayOfWeek.MONDAY; else -> if (store.english) WeekFields.of(Locale.getDefault()).firstDayOfWeek else DayOfWeek.SATURDAY }
    fun hijri(d: LocalDate) = HijrahDate.from(d.plusDays(shift))
    fun month(d: LocalDate) = HIJRI[hijri(d).get(ChronoField.MONTH_OF_YEAR) - 1].let { store.tr(it.first, it.second) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (on, back) = if (store.english) "right" to "left" else "left" to "right"
            Press(back, store.tr("الشهر اللي قبل", "Month before"), 44.dp) { ahead-- }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { ahead = 0 }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(store.part("MMMM yyyy", first), fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                val last = first.with(TemporalAdjusters.lastDayOfMonth())
                Text((listOf(month(first), month(last)).distinct().joinToString(" – ")) + " " + hijri(last).get(ChronoField.YEAR), color = g.gold, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 1)
            }
            Press(on, store.tr("الشهر اللي بعد", "Month after"), 44.dp) { ahead++ }
        }
        Row(Modifier.fillMaxWidth()) {
            for (i in 0..6) Text(first.with(TemporalAdjusters.nextOrSame(start)).plusDays(i.toLong()).let { if (store.english) store.part("EEEEE", it) else "نثرخجسح"[it.dayOfWeek.ordinal].toString() }, Modifier.weight(1f), color = g.soft, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        }
        val from = first.with(TemporalAdjusters.previousOrSame(start))
        for (week in 0..5) {
            val row = (0..6).map { from.plusDays(week * 7L + it) }
            if (row.none { it.month == first.month }) continue
            Row(Modifier.fillMaxWidth()) {
                row.forEach { d ->
                    val mine = d.month == first.month
                    val now = d == today
                    Column(Modifier.weight(1f).height(38.dp).padding(horizontal = 2.dp).clip(RoundedCornerShape(12.dp)).background(if (now) SolidColor(g.accent) else SolidColor(Color.Transparent)).alpha(if (mine) 1f else 0f).then(if (mine) Modifier else Modifier.clearAndSetSemantics { }),
                        Arrangement.Center, Alignment.CenterHorizontally) {
                        Text("${d.dayOfMonth}", color = if (now) g.onAccent else if (d.dayOfWeek == DayOfWeek.FRIDAY) g.gold else g.text, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = if (now) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                        Text("${hijri(d).get(ChronoField.DAY_OF_MONTH)}", color = if (now) g.onAccent.copy(alpha = 0.85f) else g.soft, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ---------- Controls ----------

@Composable
fun ControlPage(store: Store, onClose: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val quiet = remember { context.getSystemService(NotificationManager::class.java) }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
    val lamp = remember { runCatching { camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true } }.getOrNull() }
    // Looked at while it is seen: the keys on the side and the phone's own panel change these as well.
    var beat by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(800); beat++ } }
    var lit by remember { mutableStateOf(false) }
    DisposableEffect(lamp) {
        val hear = object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, on: Boolean) { if (id == lamp) lit = on } }
        if (lamp != null) camera.registerTorchCallback(hear, android.os.Handler(android.os.Looper.getMainLooper()))
        onDispose { if (lamp != null) camera.unregisterTorchCallback(hear) }
    }
    fun go(i: Intent) { runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; onClose() }
    val loudest = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    val loud = remember(beat) { audio.getStreamVolume(AudioManager.STREAM_MUSIC) / loudest.toFloat() }
    val may = remember(beat) { Settings.System.canWrite(context) }
    val bright = remember(beat) { (Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0f, 1f).pow(1 / 2.2f) }
    val ring = remember(beat) { audio.ringerMode }
    val still = remember(beat) { quiet.currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN } }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Level(if (loud == 0f) "mute" else "speaker", store.tr("صوت الموسيقى", "Music volume"), loud) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * loudest).roundToInt(), 0) }
        if (may) Level("DHUHR", store.tr("السطوع", "Brightness"), bright) {
            // While the phone chooses for itself it would take the hand off this again.
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (it.pow(2.2f) * 255).roundToInt().coerceIn(1, 255))
        } else Allow(store.tr("السطوع من هون", "Brightness from here"), store.tr("بدو إذن «تعديل إعدادات النظام»، وبيستعمله للسطوع بس.", "It needs “modify system settings”, and uses it for nothing else."), store.tr("السماح", "Allow")) {
            go(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), Arrangement.SpaceBetween) {
            if (lamp != null) Switchy("lamp", store.tr("الكشاف", "Torch"), lit) { runCatching { camera.setTorchMode(lamp, !lit) } }
            Switchy(when (ring) { AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"; AudioManager.RINGER_MODE_SILENT -> "SILENT"; else -> "NOTIFY" },
                when (ring) { AudioManager.RINGER_MODE_VIBRATE -> store.tr("هزاز", "Vibrate"); AudioManager.RINGER_MODE_SILENT -> store.tr("صامت", "Silent"); else -> store.tr("رنين", "Ring") }, ring != AudioManager.RINGER_MODE_NORMAL) {
                runCatching { audio.ringerMode = if (ring == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL }; beat++
            }
            Switchy("ISHA", store.tr("عدم الإزعاج", "Quiet"), still) {
                if (!quiet.isNotificationPolicyAccessGranted) go(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                else { quiet.setInterruptionFilter(if (still) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY); beat++ }
            }
            Switchy("wifi", store.tr("الواي فاي", "Wi-Fi"), false) { go(Intent(Settings.Panel.ACTION_WIFI)) }
            Switchy("bluetooth", store.tr("بلوتوث", "Bluetooth"), false) { go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        }
    }
}

@Composable
private fun Allow(title: String, sub: String, key: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold); Text(sub, color = LocalGlass.current.soft, fontSize = 14.sp, lineHeight = 20.sp) }
    Key(key, false, onClick = onClick)
}

@Composable
private fun Switchy(name: String, label: String, on: Boolean, onClick: () -> Unit) {
    val g = LocalGlass.current
    Column(Modifier.width(66.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).semantics(true) { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on) }.padding(vertical = 3.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(50.dp).clip(CircleShape).background(if (on) SolidColor(g.accent) else SolidColor(g.text.copy(alpha = 0.10f))).border(1.dp, g.text.copy(alpha = 0.14f), CircleShape), Alignment.Center) { Mark(name, if (on) g.onAccent else g.text, 23.dp) }
        Text(label, color = if (on) g.text else g.soft, fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

/** A thick bar that is pushed along, as in the Windows program's control panel. */
@Composable
private fun Level(name: String, label: String, value: Float, onChange: (Float) -> Unit) {
    val g = LocalGlass.current
    val fine = LocalSkin.current.fine
    var held by remember { mutableStateOf<Float?>(null) }
    val change by rememberUpdatedState(onChange)
    // What it was set to comes back a moment later.
    LaunchedEffect(held, value) { if (held != null) { delay(1200); held = null } }
    val part = held ?: value
    val shape = RoundedCornerShape(20.dp)
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Box(Modifier.fillMaxWidth().height(52.dp).clip(shape).background(g.text.copy(alpha = 0.10f)).border(1.dp, g.text.copy(alpha = 0.14f), shape).semantics {
        contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f); setProgress { change(it.coerceIn(0f, 1f)); true }
    }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val from = held ?: part
            var along = false
            // Pushed, not touched: a finger on its way to another page must not make the phone loud.
            while (true) {
                val c = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                val way = c.position - down.position
                if (!along && abs(way.y) > 8.dp.toPx() && abs(way.y) > abs(way.x)) break
                if (!along && abs(way.x) > 3.dp.toPx()) along = true
                if (along) { if (c.isConsumed) break; c.consume(); held = (from + way.x / size.width * (if (rtl) -1 else 1)).coerceIn(0f, 1f).also(change) }
                if (!c.pressed) break
            }
        }
    }) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(Brush.horizontalGradient(listOf(fine.copy(alpha = 0.55f), fine.copy(alpha = 0.85f)).let { if (rtl) it.reversed() else it })))
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Mark(name, g.text, 23.dp)
            Text(label, Modifier.weight(1f).clearAndSetSemantics { }, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("${(part * 100).roundToInt()}%", Modifier.clearAndSetSemantics { }, fontSize = 15.sp, maxLines = 1)
        }
    }
}

// ---------- Shelf ----------

@Composable
fun ShelfPage(store: Store, tallest: Dp, onClose: () -> Unit) {
    settingsVersion(store)
    val context = LocalContext.current
    val g = LocalGlass.current
    val board = remember { context.getSystemService(ClipboardManager::class.java) }
    val all = Everyday.shelf(store)
    var said by remember { mutableStateOf("") }
    LaunchedEffect(said) { if (said.isNotEmpty()) { delay(3500); said = "" } }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Head("shelf", store.tr("الرف", "Shelf"), said.ifEmpty { if (all.isEmpty()) "" else store.tr("المس نص لتنسخه", "Touch one to copy it") }) {
            Key(store.tr("حط المنسوخ", "Put copied"), true) {
                // Only now, and only because somebody asked: Android shows a note of it as well.
                val clip = board.primaryClip
                val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty().take(4000)
                val secret = clip?.description?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true
                said = when { secret -> store.tr("هاي كلمة سر، ما بحفظها", "That is a password; not kept"); text.isEmpty() -> store.tr("ما في نص منسوخ", "No text was copied"); else -> { Everyday.put(store, text); store.tr("انحط عالرف", "Kept") } }
            }
        }
        if (all.isEmpty()) Text(store.tr("انسخ أي نص، وبعدها حطه هون لترجعله وقت ما بدك. بيضل على تلفونك.", "Copy some text, then put it here to come back to it. It stays on your phone."), Modifier.fillMaxWidth().padding(vertical = 14.dp), color = g.soft, fontSize = 15.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
        else LazyColumn(Modifier.fillMaxWidth().heightIn(max = tallest).clip(RoundedCornerShape(18.dp)), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(all, { it }) { t ->
                Item(Modifier.animateItem(), store.tr("احذف", "Delete"), { Everyday.take(store, t) }, { board.setPrimaryClip(ClipData.newPlainText("", t)); onClose() }) {
                    Cut(t, 16, Modifier.weight(1f).padding(vertical = 9.dp), lines = 2)
                }
            }
        }
    }
}
