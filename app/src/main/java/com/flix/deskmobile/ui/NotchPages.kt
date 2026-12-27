package com.flix.deskmobile.ui

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.flix.deskmobile.Store
import com.flix.deskmobile.notch.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZonedDateTime
import kotlin.math.abs

// ---------- Small helpers ----------

val Glass.good get() = if (dark) Color(0xFF5BD98A) else Color(0xFF157A40)
val Glass.bad get() = if (dark) Color(0xFFFF8A80) else Color(0xFFB3261E)

/** The part of the app that hears about notifications and music; the phone's own page for allowing it wants its name. */
private val LISTENER = ComponentName("com.flix.deskmobile", "com.flix.deskmobile.notch.NotchListener")

fun hearing(c: Context) = c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(LISTENER)

/** Asked once each time a page is built, not with every picture. */
@Composable
private fun heard(): Boolean { val c = LocalContext.current; return remember { hearing(c) } }

fun askHearing(c: Context) = c.startActivity(
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, LISTENER.flattenToString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

/** 4:32, or 1:04:32. A countdown rounds [up], so that it says 0:00 only when it is over. */
fun clockOf(ms: Long, up: Boolean = false): String {
    val s = (if (up) ms + 999 else ms).coerceAtLeast(0) / 1000
    val l = java.util.Locale.ENGLISH
    return if (s >= 3600) "%d:%02d:%02d".format(l, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(l, s / 60, s % 60)
}

fun minutesText(store: Store, n: Long) = store.tr(
    when (n) { 1L -> "دقيقة"; 2L -> "دقيقتان"; in 3..10 -> "$n دقائق"; else -> "$n دقيقة" }, if (n == 1L) "1 minute" else "$n minutes",
)

fun full(store: Store, p: Power) = when {
    p.percent >= 100 -> store.tr("ممتلئة", "Full")
    !p.charging -> store.tr("غير موصول بالشاحن", "Not charging")
    p.minutesToFull == null -> ""
    p.minutesToFull < 60 -> store.tr("تمتلئ بعد ${minutesText(store, p.minutesToFull.toLong())}", "Full in ${minutesText(store, p.minutesToFull.toLong())}")
    else -> store.tr("تمتلئ بعد ${p.minutesToFull / 60} س ${p.minutesToFull % 60} د", "Full in ${p.minutesToFull / 60} h ${p.minutesToFull % 60} min")
}

/** What is left of a timer, moving on at each whole second and standing still while paused. */
@Composable
fun leftOf(t: Countdown): Long {
    fun now() = t.left ?: (t.endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
    var left by remember(t) { mutableLongStateOf(now()) }
    LaunchedEffect(t) { while (t.left == null && left > 0) { delay((left - 1) % 1000 + 1); left = now() } }
    return left
}

/** Whole minutes until the prayer, looked at more often once it is near. */
@Composable
fun minutesTo(next: NextPrayer?): Long? {
    if (next == null) return null
    fun now() = (Duration.between(ZonedDateTime.now(next.at.zone), next.at).seconds + 59).floorDiv(60)
    var minutes by remember(next) { mutableLongStateOf(now()) }
    LaunchedEffect(next) { while (true) { delay(if (minutes < 45) 5_000 else 60_000); minutes = now() } }
    return minutes
}

/** Where the song is now. */
@Composable
private fun placeOf(s: Song): Long {
    fun now() = (if (s.playing) s.position + SystemClock.elapsedRealtime() - s.at else s.position).coerceIn(0, s.length.coerceAtLeast(0))
    var place by remember(s) { mutableLongStateOf(now()) }
    LaunchedEffect(s) { while (s.playing) { delay(500); place = now() } }
    return place
}

/**
 * Writing that ends in "…" after a whole word. The phone's own way cuts an Arabic word in the middle,
 * which changes its shape and width, and the dots are lost over the edge.
 */
@Composable
fun Cut(text: String, size: Int, modifier: Modifier = Modifier, lines: Int = 1, weight: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified) {
    var end by remember(text) { mutableIntStateOf(text.length) }
    Text(
        if (end < text.length) text.take(end).trimEnd(' ', '،', ',', '.') + "…" else text, modifier,
        color = color, fontSize = size.sp, lineHeight = (size * 1.4f).sp, fontWeight = weight, maxLines = lines, overflow = TextOverflow.Clip,
        onTextLayout = {
            if (it.multiParagraph.didExceedMaxLines && end > 1) {
                val seen = it.getLineEnd(it.lineCount - 1, true)
                end = if (seen < end) seen else text.lastIndexOf(' ', end - 2).takeIf { space -> space > 0 } ?: (end * 9 / 10)
            }
        },
    )
}

// ---------- Small drawings ----------

private fun bolt(u: Float) = Path().apply {
    moveTo(13.4f * u, 3.4f * u); lineTo(6.4f * u, 13.2f * u); lineTo(11.2f * u, 13.2f * u)
    lineTo(10.2f * u, 20.6f * u); lineTo(17.6f * u, 10.2f * u); lineTo(12.6f * u, 10.2f * u); close()
}

/** The app's glyphs and the few that only Notchi needs, on the same 24-unit square and with the same line. */
fun DrawScope.mark(name: String, color: Color) {
    val u = size.minDimension / 24f
    val line = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    fun seg(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, p(x1, y1), p(x2, y2), line.width, StrokeCap.Round)
    fun shape(vararg at: Float, close: Boolean = true) = Path().apply {
        moveTo(at[0] * u, at[1] * u)
        for (i in 2 until at.size step 2) lineTo(at[i] * u, at[i + 1] * u)
        if (close) close()
    }
    // Filled and drawn around as well, which rounds the corners.
    fun solid(path: Path) { drawPath(path, color); drawPath(path, color, style = line) }
    fun bar(x: Float) = drawRoundRect(color, p(x, 5f), Size(3.8f * u, 14f * u), CornerRadius(1.5f * u))
    when (name) {
        "bolt" -> solid(bolt(u))
        "music" -> {
            drawOval(color, p(4.2f, 15.2f), Size(6.2f * u, 5f * u)); drawOval(color, p(13.6f, 13.2f), Size(6.2f * u, 5f * u))
            seg(9.6f, 17.4f, 9.6f, 6.4f); seg(19f, 15.4f, 19f, 4.2f); drawPath(shape(9.6f, 5.6f, 19f, 3.6f, 19f, 6.6f, 9.6f, 8.6f), color)
        }
        "timer" -> { drawCircle(color, 7.8f * u, p(12f, 13.6f), style = line); seg(12f, 13.6f, 12f, 9.4f); seg(9.8f, 2.6f, 14.2f, 2.6f); seg(12f, 2.6f, 12f, 5.6f); seg(18.4f, 6.4f, 19.6f, 5.2f) }
        "play" -> solid(shape(8.4f, 5.6f, 18.4f, 12f, 8.4f, 18.4f))
        "pause" -> { bar(6.4f); bar(13.8f) }
        "next" -> { solid(shape(4.6f, 6.4f, 13.4f, 12f, 4.6f, 17.6f)); seg(18.6f, 6.2f, 18.6f, 17.8f) }
        "previous" -> { solid(shape(19.4f, 6.4f, 10.6f, 12f, 19.4f, 17.6f)); seg(5.4f, 6.2f, 5.4f, 17.8f) }
        "stop" -> drawRoundRect(color, p(6f, 6f), Size(12 * u, 12 * u), CornerRadius(2.6f * u))
        "plus" -> { seg(12f, 5f, 12f, 19f); seg(5f, 12f, 19f, 12f) }
        "minus" -> seg(5f, 12f, 19f, 12f)
        // The handle, and the way it is pulled.
        "touch" -> { seg(7f, 4.6f, 17f, 4.6f); seg(12f, 9.4f, 12f, 19.4f); drawPath(shape(7.4f, 15f, 12f, 19.6f, 16.6f, 15f, close = false), color, style = line) }
        "close" -> { seg(6f, 6f, 18f, 18f); seg(18f, 6f, 6f, 18f) }
        "up" -> drawPath(shape(6f, 14.6f, 12f, 8.6f, 18f, 14.6f, close = false), color, style = line)
        "left" -> drawPath(shape(14.6f, 6f, 8.6f, 12f, 14.6f, 18f, close = false), color, style = line)
        "right" -> drawPath(shape(9.4f, 6f, 15.4f, 12f, 9.4f, 18f, close = false), color, style = line)
        "again" -> { drawArc(color, -50f, 290f, false, p(5f, 5f), Size(14 * u, 14 * u), style = line); drawPath(shape(16.9f, 2.6f, 17.3f, 7.2f, 12.9f, 6.6f, close = false), color, style = line) }
        "sky" -> {
            drawArc(color, 150f, 176f, false, p(12.2f, 3.6f), Size(7.6f * u, 7.6f * u), style = line)
            for ((a, b) in listOf((16f to 1.2f) to (16f to 1.3f), (20.6f to 3.2f) to (20.7f to 3.1f), (22.7f to 7.6f) to (22.8f to 7.6f))) seg(a.first, a.second, b.first, b.second)
            drawPath(Path().apply { moveTo(7f * u, 19.6f * u); cubicTo(4.2f * u, 19.6f * u, 2.4f * u, 17.8f * u, 2.4f * u, 15.6f * u); cubicTo(2.4f * u, 13.4f * u, 4.1f * u, 11.8f * u, 6.2f * u, 11.7f * u); cubicTo(6.9f * u, 9.5f * u, 8.8f * u, 8.2f * u, 11f * u, 8.2f * u); cubicTo(13.9f * u, 8.2f * u, 16f * u, 10.2f * u, 16.3f * u, 12.8f * u); cubicTo(18.4f * u, 12.9f * u, 19.8f * u, 14.3f * u, 19.8f * u, 16.2f * u); cubicTo(19.8f * u, 18.2f * u, 18.3f * u, 19.6f * u, 16.3f * u, 19.6f * u); close() }, color, style = line)
        }
        "tasks" -> { for (y in listOf(6.4f, 17.6f)) seg(12.4f, y, 20f, y); seg(12.4f, 12f, 17.6f, 12f); drawPath(shape(3.8f, 6.6f, 5.6f, 8.4f, 8.8f, 4.6f, close = false), color, style = line); drawPath(shape(3.8f, 17.8f, 5.6f, 19.6f, 8.8f, 15.8f, close = false), color, style = line) }
        "water" -> drawPath(Path().apply { moveTo(12f * u, 3f * u); cubicTo(15.4f * u, 7.4f * u, 18.6f * u, 10.8f * u, 18.6f * u, 14.6f * u); cubicTo(18.6f * u, 18.4f * u, 15.6f * u, 21f * u, 12f * u, 21f * u); cubicTo(8.4f * u, 21f * u, 5.4f * u, 18.4f * u, 5.4f * u, 14.6f * u); cubicTo(5.4f * u, 10.8f * u, 8.6f * u, 7.4f * u, 12f * u, 3f * u); close() }, color, style = line).also { drawArc(color, 20f, 70f, false, p(8.4f, 11f), Size(7.2f * u, 7.2f * u), style = line) }
        "alarm" -> { drawCircle(color, 7.4f * u, p(12f, 13f), style = line); drawPath(shape(12f, 9f, 12f, 13.2f, 14.8f, 14.8f, close = false), color, style = line); seg(3.8f, 6.6f, 6.8f, 4f); seg(20.2f, 6.6f, 17.2f, 4f) }
        "sliders" -> for ((k, x) in listOf(5.6f, 12f, 18.4f).withIndex()) { val y = listOf(14.8f, 8.4f, 13f)[k]; seg(x, 4f, x, y - 2.4f); seg(x, y + 2.4f, x, 20f); drawCircle(color, 2.3f * u, p(x, y), style = line) }
        "shelf" -> { drawRoundRect(color, p(5f, 4.6f), Size(14 * u, 16 * u), CornerRadius(3f * u), line); drawRoundRect(color, p(8.8f, 2.6f), Size(6.4f * u, 4 * u), CornerRadius(1.6f * u)); seg(8.6f, 11.4f, 15.4f, 11.4f); seg(8.6f, 15.4f, 13f, 15.4f) }
        "headset" -> { drawArc(color, 180f, 180f, false, p(4f, 4.4f), Size(16 * u, 17 * u), style = line); for (x in listOf(3.6f, 16.2f)) drawRoundRect(color, p(x, 12.6f), Size(4.2f * u, 7.4f * u), CornerRadius(1.9f * u)) }
        "speaker", "mute" -> { solid(shape(4.6f, 10f, 7.4f, 10f, 11.4f, 6.6f, 11.4f, 17.4f, 7.4f, 14f, 4.6f, 14f)); if (name == "mute") { seg(15.4f, 9.6f, 20.2f, 14.4f); seg(20.2f, 9.6f, 15.4f, 14.4f) } else { drawArc(color, -45f, 90f, false, p(11f, 8.4f), Size(5.6f * u, 7.2f * u), style = line); drawArc(color, -48f, 96f, false, p(10.6f, 5f), Size(10 * u, 14 * u), style = line) } }
        "lamp" -> { drawPath(shape(7.4f, 3f, 16.6f, 3f, 16.6f, 6.4f, 14.4f, 10f, 14.4f, 21f, 9.6f, 21f, 9.6f, 10f, 7.4f, 6.4f), color, style = line); seg(7.6f, 6.6f, 16.4f, 6.6f); seg(12f, 13f, 12f, 15f) }
        "wifi" -> { for ((k, r) in listOf(3.6f, 7.4f, 11.2f).withIndex()) drawArc(color, -132f, 84f, false, p(12f - r, 18.2f - r), Size(2 * r * u, 2 * r * u), style = line).also { if (k == 0) drawCircle(color, 1.5f * u, p(12f, 18.2f)) } }
        "bluetooth" -> drawPath(shape(7f, 7.4f, 17f, 16.6f, 12f, 21f, 12f, 3f, 17f, 7.4f, 7f, 16.6f, close = false), color, style = line)
        "check" -> drawPath(shape(5.4f, 12.6f, 10f, 17.2f, 18.8f, 7.4f, close = false), color, style = line)
        "battery" -> {
            drawRoundRect(color, p(2.6f, 7f), Size(16.4f * u, 10f * u), CornerRadius(3f * u), line); seg(21.6f, 10.8f, 21.6f, 13.2f)
            drawRoundRect(color, p(5.2f, 9.6f), Size(8f * u, 4.8f * u), CornerRadius(1.2f * u))
        }
        "notchi" -> { drawRoundRect(color, p(2f, 7f), Size(20f * u, 10f * u), CornerRadius(5f * u), line); drawCircle(color, 2.4f * u, p(12f, 12f)) }
        // These two hang low in their square, which shows beside a number.
        "MAGHRIB", "SUNRISE" -> translate(top = (if (name == "MAGHRIB") -3.2f else -1.8f) * u) { glyph(name, color) }
        else -> glyph(name, color)
    }
}

val NotchPage.mark get() = when (this) {
    NotchPage.MUSIC -> "music"; NotchPage.TIMER -> "timer"; NotchPage.PRAYER -> "mosque"; NotchPage.BATTERY -> "battery"; NotchPage.NOTES -> "NOTIFY"
    NotchPage.DHIKR -> "beads"; NotchPage.TASKS -> "tasks"; NotchPage.WATER -> "water"; NotchPage.REMIND -> "alarm"; NotchPage.CALENDAR -> "month"; NotchPage.CONTROL -> "sliders"; NotchPage.WEATHER -> "sky"; NotchPage.SHELF -> "shelf"
}

@Composable
fun Mark(name: String, color: Color, size: Dp = 24.dp) = Canvas(Modifier.size(size)) { mark(name, color) }

@Composable
fun Badge(name: String, color: Color, size: Dp = 44.dp) =
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.18f)), Alignment.Center) { Mark(name, color, size * 0.55f) }

@Composable
fun Ring(part: Float, color: Color, size: Dp, wide: Dp) = Canvas(Modifier.size(size)) {
    val stroke = Stroke(wide.toPx(), cap = StrokeCap.Round)
    val inset = wide.toPx() / 2
    val box = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
    drawArc(color.copy(alpha = 0.22f), 0f, 360f, false, Offset(inset, inset), box, style = stroke)
    if (part > 0f) drawArc(color, -90f, 360f * part.coerceIn(0f, 1f), false, Offset(inset, inset), box, style = stroke)
}

@Composable
fun Cover(cover: Bitmap?, size: Dp, round: Dp) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(round)
    if (cover != null) Image(remember(cover) { cover.asImageBitmap() }, null, Modifier.size(size).clip(shape).border(0.7.dp, Color.White.copy(alpha = 0.25f), shape), contentScale = ContentScale.Crop)
    else Box(Modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(lerp(g.accent, Color.White, 0.15f), lerp(g.accent, Color.Black, 0.35f)))), Alignment.Center) { Mark("music", g.onAccent, size * 0.55f) }
}

/** Behind the letter of an app without an icon: teal, gold, blue and plum, dark enough for a white letter. */
private val TILES = listOf(Color(0xFF2F7F86), Color(0xFF8A6014), Color(0xFF2C5C9E), Color(0xFF5C5470))
private val ink = android.graphics.Paint().apply { isAntiAlias = true; color = android.graphics.Color.WHITE; typeface = android.graphics.Typeface.DEFAULT_BOLD }

/** The app's own icon, or its first letter on a colour that stays the same for each app. */
@Composable
fun AppIcon(note: Note, size: Dp) {
    val shape = RoundedCornerShape(size * 0.3f)
    if (note.icon != null) Image(remember(note.icon) { note.icon.asImageBitmap() }, null, Modifier.size(size).clip(shape), contentScale = ContentScale.Fit)
    else Canvas(Modifier.size(size).clip(shape).background(TILES[note.app.hashCode().mod(TILES.size)])) {
        val name = note.app.trim()
        if (name.isEmpty()) return@Canvas
        val letter = name.substring(0, name.offsetByCodePoints(0, 1))
        // By what is really drawn of it: many Arabic letters hang far below their line.
        val seen = android.graphics.Rect()
        ink.textSize = this.size.height * 0.52f
        ink.getTextBounds(letter, 0, letter.length, seen)
        drawIntoCanvas { it.nativeCanvas.drawText(letter, center.x - seen.exactCenterX(), center.y - seen.exactCenterY(), ink) }
    }
}

/** A round button with one glyph on it. */
@Composable
fun Press(name: String, label: String, size: Dp = 52.dp, main: Boolean = false, on: Boolean = true, onClick: () -> Unit) {
    val g = LocalGlass.current
    Box(
        Modifier.size(size).alpha(if (on) 1f else 0.35f).clip(CircleShape)
            .background(if (main) Brush.verticalGradient(listOf(lerp(g.accent, Color.White, 0.14f), g.accent)) else SolidColor(g.text.copy(alpha = 0.09f)))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (main) 0.55f else 0.28f), Color.White.copy(alpha = 0.06f))), CircleShape)
            .clickable(on, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Mark(name, if (main) g.onAccent else g.text, size * if (main) 0.44f else 0.42f) }
}

/** The same shape with words, as high as a finger. */
@Composable
fun Key(text: String, main: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.heightIn(min = 48.dp).clip(shape)
            .background(if (main) Brush.verticalGradient(listOf(lerp(g.accent, Color.White, 0.14f), g.accent)) else SolidColor(g.text.copy(alpha = 0.09f)))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (main) 0.55f else 0.28f), Color.White.copy(alpha = 0.06f))), shape)
            .clickable(onClick = onClick).padding(horizontal = 20.dp),
        Alignment.Center,
    ) { Text(text, color = if (main) g.onAccent else g.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** Nothing here: a quiet glyph and what would bring something. */
@Composable
fun Quiet(name: String, title: String, sub: String, key: String? = null, onKey: () -> Unit = {}) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Badge(name, g.accentText, 56.dp)
        Spacer(Modifier.height(2.dp))
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(sub, color = g.soft, fontSize = 15.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
        if (key != null) { Spacer(Modifier.height(4.dp)); Key(key, true, onClick = onKey) }
    }
}

@Composable
private fun NoHearing(store: Store, name: String, title: String, onClose: () -> Unit) {
    val context = LocalContext.current
    Quiet(name, title, store.tr("يحتاج إلى إذن «الوصول للإشعارات». ما يُقرأ يبقى على الهاتف.", "It needs “notification access”. What it reads stays on the phone."), store.tr("السماح", "Allow")) { askHearing(context); onClose() }
}

// ---------- Music ----------

@Composable
fun MusicPage(store: Store, song: Song?, actions: NotchActions, onClose: () -> Unit = {}) {
    val g = LocalGlass.current
    if (song == null) {
        if (heard()) Quiet("music", store.tr("لا شيء يعمل", "Nothing is playing"), store.tr("شغّل أغنية أو تلاوة من أي تطبيق لتظهر هنا.", "Play something in any app and it shows up here."))
        else NoHearing(store, "music", store.tr("لتظهر الموسيقى هنا", "To show your music here"), onClose)
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Cover(song.cover, 76.dp, 18.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Cut(song.title, 19, lines = 2, weight = FontWeight.Bold)
                Cut(song.artist.ifBlank { song.app }, 15, color = g.soft)
            }
        }
        // Players run from left to right in every language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (song.length > 0) { Spacer(Modifier.height(6.dp)); Position(store, song, actions) } else Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Press("previous", store.tr("السابقة", "Previous"), on = song.canPrevious) { actions.previous() }
                Press(if (song.playing) "pause" else "play", if (song.playing) store.tr("إيقاف مؤقت", "Pause") else store.tr("تشغيل", "Play"), 66.dp, true) { actions.playPause() }
                Press("next", store.tr("التالية", "Next"), on = song.canNext) { actions.next() }
            }
        }
    }
}

@Composable
private fun Position(store: Store, song: Song, actions: NotchActions) {
    val g = LocalGlass.current
    val fine = LocalSkin.current.fine
    val place = placeOf(song)
    val current by rememberUpdatedState(song)
    var held by remember { mutableStateOf<Float?>(null) }
    var touching by remember { mutableStateOf(false) }
    // The player needs a moment to follow; until then the bar stays where the finger left it.
    LaunchedEffect(touching, song.at) { if (!touching && held != null) { delay(700); held = null } }
    val part = held ?: (place.toFloat() / song.length)
    val thick = animateFloatAsState(if (touching) 1f else 0f, spring(1f, 700f), label = "thick")
    val label = store.tr("موضع الأغنية", "Position")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        val wide = with(LocalDensity.current) { 15.sp.toDp() } * if (song.length >= 3600_000) 4.1f else 2.8f
        Text(clockOf((part * song.length).toLong()), Modifier.width(wide).clearAndSetSemantics { }, color = g.soft, fontSize = 15.sp, maxLines = 1)
        Canvas(
            Modifier.weight(1f).height(48.dp).semantics {
                contentDescription = label
                stateDescription = store.tr("${clockOf((part * song.length).toLong())} من ${clockOf(song.length)}", "${clockOf((part * song.length).toLong())} of ${clockOf(song.length)}")
                progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f)
                if (song.canSeek) setProgress { actions.seek((it * song.length).toLong()); true }
            }.then(if (!song.canSeek) Modifier else Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                    touching = true; held = at(down.position.x)
                    // Along the bar it is taken before the pages could slide with it. Upwards it is left to the card, which
                    // closes; and a finger that strays too far from the bar did not mean the song.
                    var along = false
                    var meant = false
                    while (true) {
                        val change = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                        val way = change.position - down.position
                        if (abs(way.y) > 24.dp.toPx() || !along && abs(way.y) > 4.dp.toPx() && abs(way.y) > abs(way.x)) break
                        if (abs(way.x) > 4.dp.toPx()) along = true
                        if (along) { if (change.isConsumed) break; change.consume() }
                        held = at(change.position.x)
                        if (!change.pressed) { meant = true; break }
                    }
                    if (meant) held?.let { actions.seek((it * current.length).toLong()) } else held = null
                    touching = false
                }
            }),
        ) {
            val h = lerp(5.dp, 9.dp, thick.value).toPx()
            val r = CornerRadius(h / 2)
            val top = center.y - h / 2
            val x = size.width * part.coerceIn(0f, 1f)
            drawRoundRect(g.text.copy(alpha = 0.18f), Offset(0f, top), Size(size.width, h), r)
            drawRoundRect(fine, Offset(0f, top), Size(maxOf(x, h), h), r)
            if (song.canSeek) drawCircle(if (g.dark) Color.White else fine, lerp(6.dp, 9.dp, thick.value).toPx(), Offset(x.coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), center.y))
        }
        Text(clockOf(song.length), Modifier.width(wide).clearAndSetSemantics { }, color = g.soft, fontSize = 15.sp, maxLines = 1, textAlign = TextAlign.End)
    }
}

// ---------- Timer ----------

/** Focus and break take turns; the fourth break is the long one. Which one it is, is kept as "focus_at", -1 for a plain timer. */
private const val ROUNDS = 8
private fun focusMinutes(store: Store, at: Int) = if (at % 2 == 0) store.int("focus_long", 25) else if (at == ROUNDS - 1) store.int("focus_rest", 15) else store.int("focus_short", 5)
private fun focusName(store: Store, at: Int) = if (at % 2 == 0) store.tr("تركيز ${at / 2 + 1} من 4", "Focus ${at / 2 + 1} of 4") else store.tr("راحة", "Break")

@Composable
fun TimerPage(store: Store, timer: Countdown?, ringing: Boolean, actions: NotchActions) {
    val g = LocalGlass.current
    val fine = LocalSkin.current.fine
    if (ringing) {
        Row(Modifier.fillMaxWidth().heightIn(min = 148.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Badge("timer", g.accentText, 84.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                val at = store.int("focus_at", -1)
                Text(if (at < 0) store.tr("انتهى الوقت", "Time is up") else if (at % 2 == 0) store.tr("انتهت جولة التركيز", "Focus is over") else store.tr("انتهت الراحة", "The break is over"), fontSize = if (at < 0) 24.sp else 20.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                if (at < 0) Key(store.tr("إيقاف", "Stop"), true, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { actions.stopTimer() }
                else {
                    val next = (at + 1) % ROUNDS
                    Key(minutesText(store, focusMinutes(store, next).toLong()).let { if (next % 2 == 0) store.tr("تركيز $it", "Focus $it") else store.tr("راحة $it", "Break $it") }, true, Modifier.fillMaxWidth().heightIn(min = 54.dp)) { store.set("focus_at", next); actions.startTimer(focusMinutes(store, next) * 60_000L) }
                    Key(store.tr("يكفي", "Enough"), false, Modifier.fillMaxWidth()) { store.set("focus_at", -1); actions.stopTimer() }
                }
            }
        }
        return
    }
    if (timer != null) {
        val left = leftOf(timer)
        val round = store.int("focus_at", -1)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            Press("stop", store.tr("إنهاء", "Stop"), 56.dp) { store.set("focus_at", -1); actions.stopTimer() }
            Box(Modifier.size(148.dp), Alignment.Center) {
                Ring(left.toFloat() / timer.length, fine, 148.dp, 8.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val digits = clockOf(left, up = true)
                    Text(digits, fontSize = with(LocalDensity.current) { (if (digits.length > 5) 29.dp else 40.dp).toSp() }, fontWeight = FontWeight.Medium, maxLines = 1)
                    Text(if (timer.left != null) store.tr("متوقف", "Paused") else if (round >= 0) focusName(store, round) else store.tr("من ${minutesText(store, (timer.length + 59_999) / 60_000)}", "of ${minutesText(store, (timer.length + 59_999) / 60_000)}"), color = g.soft, fontSize = with(LocalDensity.current) { minOf(15.sp.toDp(), 21.dp).toSp() }, maxLines = 1)
                }
            }
            if (timer.left == null) Press("pause", store.tr("إيقاف مؤقت", "Pause"), 56.dp, true) { actions.pauseTimer() }
            else Press("play", store.tr("متابعة", "Resume"), 56.dp, true) { actions.resumeTimer() }
        }
        return
    }
    fun start(minutes: Int, round: Int = -1) { store.set("focus_at", round); actions.startTimer(minutes * 60_000L) }
    var own by remember { mutableIntStateOf(store.int("notch_minutes", 20)) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        Head("timer", store.tr("مؤقت", "Timer"), store.tr("المس مدة ليبدأ", "Tap one to start"))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp)) {
            listOf(1, 3, 5, 10, 15, 30).forEach { n ->
                val label = minutesText(store, n.toLong())
                Column(
                    Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(g.text.copy(alpha = 0.09f))
                        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.06f))), CircleShape)
                        .clickable(onClickLabel = label) { start(n) }.semantics(true) { contentDescription = label },
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) { Text("$n", fontSize = with(LocalDensity.current) { 20.dp.toSp() }, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            fun put(n: Int) { own = n.coerceIn(1, 600); store.set("notch_minutes", own) }
            Held("minus", store.tr("أقل", "Less")) { put(own - 1) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$own", fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(store.tr("دقيقة", "minutes"), color = g.soft, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 1)
            }
            Held("plus", store.tr("أكثر", "More")) { put(own + 1) }
            Spacer(Modifier.width(8.dp))
            Key(store.tr("ابدأ", "Start"), true, Modifier.widthIn(min = 100.dp)) { start(own) }
        }
        Key(minutesText(store, focusMinutes(store, 0).toLong()).let { store.tr("تركيز $it ثم راحة", "Focus $it, then a break") }, false, Modifier.fillMaxWidth()) { start(focusMinutes(store, 0), 0) }
    }
}

@Composable
fun Head(name: String, title: String, sub: String = "", end: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    val g = LocalGlass.current
    Mark(name, g.accentText, 22.dp)
    Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    Cut(sub, 15, Modifier.weight(1f), color = g.soft)
    end()
}

/** Goes on by itself while it is held, faster the longer. */
@Composable
private fun Held(name: String, label: String, onStep: () -> Unit) {
    val g = LocalGlass.current
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(g.text.copy(alpha = 0.09f)).border(1.dp, g.text.copy(alpha = 0.14f), CircleShape)
            .semantics { contentDescription = label; onClickAction(label) { step() } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    step()
                    val run = scope.launch { var wait = 320L; delay(420); while (true) { step(); delay(wait); wait = (wait * 82 / 100).coerceAtLeast(35) } }
                    waitForUpOrCancellation()
                    run.cancel()
                }
            },
        Alignment.Center,
    ) { Mark(name, g.text, 20.dp) }
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.onClickAction(label: String, act: () -> Unit) {
    this[androidx.compose.ui.semantics.SemanticsActions.OnClick] = androidx.compose.ui.semantics.AccessibilityAction(label) { act(); true }
}

// ---------- Prayer ----------

@Composable
fun PrayerPage(store: Store, next: NextPrayer?, onOpen: (String) -> Unit) {
    if (next == null) {
        Quiet("mosque", store.tr("اختر مدينتك أولًا", "Choose your city first"), store.tr("ليظهر هنا وقت الصلاة القادمة وكم بقي.", "Then the next prayer and the time left show up here."), store.tr("اختر المدينة", "Choose a city")) { onOpen("settings") }
        return
    }
    val left by produceState(Duration.between(store.now(), next.at), next) { while (true) { delay(1000 - System.currentTimeMillis() % 1000); value = Duration.between(store.now(), next.at) } }
    val large = LocalDensity.current.fontScale > 1.4f
    val open = store.tr("افتح التطبيق", "Open the app")
    @Composable fun Left(modifier: Modifier) = Text(
        if (left.isNegative) store.tr("حان الوقت", "It is time") else clockOf(left.toMillis()).let { store.tr("بقي $it", "in $it") },
        modifier.clip(CircleShape).background(Color(0xFF0B1B33).copy(alpha = 0.60f)).border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape).padding(horizontal = 13.dp, vertical = 6.dp),
        color = Color.White, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1,
    )
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = open) { onOpen("home") }) {
        PrayerSky(store, next, Modifier.matchParentSize())
        // Large letters would run into each other here.
        if (!large) Left(Modifier.align(Alignment.TopEnd).padding(12.dp))
        Column(Modifier.fillMaxWidth().heightIn(min = 168.dp).padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.SpaceBetween) {
            Column {
                Text(store.tr("الصلاة القادمة", "Next prayer"), color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp)
                val name = store.name(next.prayer, next.at.toLocalDate())
                if (store.english) Text(name, color = Color.White, fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold) else Naskh(name, 38, color = Color.White)
                if (large) Left(Modifier.padding(vertical = 8.dp))
            }
            Text(store.clock(next.at), color = Color.White, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Normal, maxLines = 1)
        }
    }
}

/** The sky as it will be when the prayer comes in, the mosque to the side of the words. */
@Composable
fun PrayerSky(store: Store, next: NextPrayer, modifier: Modifier) {
    val dark = LocalGlass.current.dark
    val light = when (next.prayer.name) { "ISHA", "FAJR" -> Light(false, 0.32f); "SUNRISE" -> Light(true, 0.1f); "DHUHR" -> Light(true, 0.45f); "ASR" -> Light(true, 0.72f); else -> Light(true, 0.93f) }
    // On a light card black would be a hole: there it stands on navy, in a gold frame.
    val ground = if (dark) Color(0xFF0B0D14) else Color(0xFF141A38)
    Box(modifier.background(ground).border(1.dp, if (dark) Color.White.copy(alpha = 0.28f) else Color(0xFFC9A455).copy(alpha = 0.60f), RoundedCornerShape(20.dp))) {
        SkyScene(skyOf(next.prayer), light, remember { moonDay(store) }, ground, Modifier.fillMaxSize().padding(1.dp).clip(RoundedCornerShape(19.dp)), 0.62f, if (store.english) 0.72f else 0.28f)
        // Shades behind the words: to their side, and below, where every sky is at its brightest.
        Spacer(Modifier.fillMaxSize().drawBehind {
            val shade = Color(0xFF0B1B33)
            drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent).let { if (store.english) it else it.reversed() }))
            drawRect(Brush.verticalGradient(0.50f to shade.copy(alpha = 0f), 0.85f to shade.copy(alpha = 0.55f), 1f to shade.copy(alpha = 0.55f)))
        })
    }
}

// ---------- Battery ----------

@Composable
fun BatteryPage(store: Store, power: Power) {
    val g = LocalGlass.current
    // Colour is for what matters: green while it charges, red when it is nearly empty, else a calm grey.
    val colour = when { power.charging -> g.good; power.percent <= 15 -> g.bad; g.dark -> Color(0xFFC9D0DA); else -> Color(0xFF5F6B73) }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${power.percent}%", fontSize = 48.sp, lineHeight = 56.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(if (power.charging && power.percent < 100) store.tr("يُشحن الآن", "Charging") else full(store, power), fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = if (power.charging) g.good else g.text)
            if (power.charging && power.percent < 100 && power.minutesToFull != null) Text(full(store, power), color = g.soft, fontSize = 15.sp, lineHeight = 22.sp)
        }
        BatteryArt(power, colour, Modifier.size(158.dp, 82.dp))
    }
}

/** A battery of glass with its charge standing in it. */
@Composable
private fun BatteryArt(power: Power, colour: Color, modifier: Modifier) {
    val g = LocalGlass.current
    val level = remember { Animatable(0f) }
    LaunchedEffect(power.percent) { level.animateTo(power.percent / 100f, spring(0.85f, 90f)) }
    Canvas(modifier) {
        val nub = 7.dp.toPx()
        val body = Size(size.width - nub - 3.dp.toPx(), size.height)
        val round = 22.dp.toPx()
        drawRoundRect(Brush.verticalGradient(listOf(g.text.copy(alpha = 0.05f), g.text.copy(alpha = 0.14f))), Offset.Zero, body, CornerRadius(round))
        drawRoundRect(g.text.copy(alpha = 0.34f), Offset(1.dp.toPx(), 1.dp.toPx()), Size(body.width - 2.dp.toPx(), body.height - 2.dp.toPx()), CornerRadius(round - 1.dp.toPx()), Stroke(2.dp.toPx()))
        drawRoundRect(g.text.copy(alpha = 0.34f), Offset(body.width + 3.dp.toPx(), size.height * 0.33f), Size(nub, size.height * 0.34f), CornerRadius(nub * 0.6f))
        val gap = 7.dp.toPx()
        val inner = Size(body.width - 2 * gap, body.height - 2 * gap)
        val r = CornerRadius(round - gap)
        val w = maxOf(inner.width * level.value, 2 * r.x)
        // The glow it throws on the glass around it.
        drawRoundRect(Brush.horizontalGradient(listOf(colour.copy(alpha = 0.22f), Color.Transparent), 0f, gap + w + 30.dp.toPx()), Offset(gap, gap), inner, r)
        drawRoundRect(Brush.verticalGradient(listOf(lerp(colour, Color.White, 0.16f), colour, lerp(colour, Color.Black, 0.10f)), gap, gap + inner.height), Offset(gap, gap), Size(w, inner.height), r)
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.02f)), gap, gap + inner.height * 0.45f), Offset(gap + 5.dp.toPx(), gap + 4.dp.toPx()), Size(maxOf(0f, w - 10.dp.toPx()), inner.height * 0.34f), CornerRadius(10.dp.toPx()))
        if (power.charging) {
            val s = 40.dp.toPx()
            // Dark around the edge, so it shows on the full and the empty part alike.
            val bolt = bolt(s / 24f).apply { translate(Offset(body.width / 2 - s / 2, body.height / 2 - s / 2)) }
            drawPath(bolt, Color.Black.copy(alpha = 0.35f), style = Stroke(s * 0.19f, join = StrokeJoin.Round))
            drawPath(bolt, Color.White, style = Stroke(s * 0.07f, join = StrokeJoin.Round))
            drawPath(bolt, Color.White)
        }
    }
}

// ---------- Notifications ----------

/**
 * Nothing is deleted at once: what was cleared only leaves the list, and for a moment it can be had back.
 * After that, or as soon as this page goes, the phone is told.
 */
@Composable
fun NotesPage(store: Store, notes: List<Note>, actions: NotchActions, onClose: () -> Unit, tallest: Dp) {
    val g = LocalGlass.current
    // By their time as well: a new message in the same chat comes under the same key.
    var leaving by remember { mutableStateOf(emptyList<Note>()) }
    val gone = remember { mutableStateListOf<Pair<String, Long>>() }
    val act by rememberUpdatedState(actions)
    fun settle() { leaving.forEach { gone.add(it.key to it.time); act.dismissNote(it.key) }; leaving = emptyList() }
    LaunchedEffect(leaving) { if (leaving.isNotEmpty()) { delay(4000); settle() } }
    DisposableEffect(Unit) { onDispose { settle() } }
    val seen = notes.filter { n -> leaving.none { it.key == n.key && it.time == n.time } && (n.key to n.time) !in gone }
    fun clear(which: List<Note>) { settle(); leaving = which }

    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        if (seen.isNotEmpty() || leaving.isNotEmpty()) Head("NOTIFY", store.tr("الإشعارات", "Notifications"), if (seen.isEmpty()) "" else "${seen.size}") {
            Crossfade(leaving.isNotEmpty(), animationSpec = tween(160), label = "undo") { undo ->
                if (undo) Key(store.tr("تراجع", "Undo"), false) { leaving = emptyList() }
                else Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable { clear(seen) }.padding(horizontal = 6.dp), Alignment.Center) {
                    Text(store.tr("امسح الكل", "Clear all"), color = g.accentText, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        } else Spacer(Modifier.height(4.dp))
        if (seen.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().heightIn(max = tallest).clip(RoundedCornerShape(20.dp)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(seen, { it.key }) { n -> NoteRow(store, n, Modifier.animateItem(), { actions.openNote(n.key); onClose() }) { clear(listOf(n)) } }
        }
        else if (heard()) Quiet("check", store.tr("لا توجد إشعارات", "No notifications"), store.tr("كل جديد يصلك يظهر هنا.", "Whatever arrives shows up here."))
        else NoHearing(store, "NOTIFY", store.tr("لتظهر إشعاراتك هنا", "To show your notifications here"), onClose)
    }
}

/** How long ago, as short as it can be said. */
private fun ago(store: Store, time: Long): String {
    val m = (System.currentTimeMillis() - time) / 60_000
    return when {
        m < 1 -> store.tr("الآن", "now")
        m < 60 -> store.tr("$m د", "$m min")
        m < 1440 -> store.tr("${m / 60} س", "${m / 60} h")
        else -> store.tr("${m / 1440} ي", "${m / 1440} d")
    }
}

@Composable
private fun NoteRow(store: Store, note: Note, modifier: Modifier, onOpen: () -> Unit, onClear: () -> Unit) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(20.dp)
    val away by rememberUpdatedState(onClear)
    val clear = store.tr("امسح", "Clear")
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (g.dark) g.text.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.70f))
            .border(1.dp, if (g.dark) g.text.copy(alpha = 0.09f) else Color(0xFF7A5510).copy(alpha = 0.16f), shape)
            .semantics { customActions = listOf(CustomAccessibilityAction(clear) { away(); true }) }
            .clickable(onClick = onOpen).heightIn(min = 68.dp).padding(start = 12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        AppIcon(note, 42.dp)
        Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cut(note.title.ifBlank { note.app }, 18, Modifier.weight(1f), weight = FontWeight.Bold)
                Text(ago(store, note.time), color = g.soft, fontSize = 15.sp, maxLines = 1)
            }
            Cut(note.text.ifBlank { note.app }, 16, lines = 2, color = g.soft)
        }
        // For the screen reader it is an action of the row, not one more stop.
        Box(Modifier.size(48.dp).clip(CircleShape).clearAndSetSemantics { }.clickable(onClick = onClear), Alignment.Center) { Mark("close", g.soft, 18.dp) }
    }
}
