package com.flix.deskmobile.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.flix.deskmobile.Store
import com.flix.deskmobile.notch.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.random.Random

/** The eyes of the Windows program's Notchi, kept as "notch_eyes". The camera is its nose, and for the last one its eye. */
val NOTCH_EYES = listOf("نوتشي" to "Notchi", "نقاط" to "Dots", "مدوّرة" to "Round", "لامعة" to "Shiny", "سعيدة" to "Happy", "قطة" to "Cat", "روبوت" to "Robot", "عين وحدة" to "One eye")
const val ONE_EYE = 7

/** How far it reaches past the camera on each side with its eyes open. */
val EYE = 27.dp

fun eyesColour(store: Store, skin: Skin): Color = when (val c = store.int("notch_eyes_color", 0)) { 0 -> skin.g.text; 1 -> skin.fine; else -> Color(c) }

/** One eye [h] high around [c]. [look] is where it looks, from -1 to 1 each way, [lid] how far it is open. */
fun DrawScope.eye(shape: Int, c: Offset, h: Float, colour: Color, ground: Color, look: Offset, lid: Float, outer: Float) {
    val at = c + Offset(look.x * h * 0.13f, look.y * h * 0.10f)
    fun oval(m: Offset, w: Float, high: Float, k: Color) = drawOval(k, Offset(m.x - w / 2, m.y - high / 2), Size(w, high))
    fun block(m: Offset, w: Float, high: Float, round: Float) = drawRoundRect(colour, Offset(m.x - w / 2, m.y - high / 2), Size(w, high), CornerRadius(minOf(round, high / 2)))
    val open = maxOf(lid, 0.10f)
    when (shape) {
        1 -> oval(at, h * 0.58f, h * 0.58f * open, colour)
        2 -> { oval(c, h * 0.94f, h * 0.94f * open, colour); if (lid > 0.4f) drawCircle(ground, h * 0.23f * lid, c + Offset(look.x, look.y) * (h * 0.17f)) }
        3 -> { oval(at, h * 0.92f, h * 1.0f * open, colour); if (lid > 0.4f) { drawCircle(ground, h * 0.155f * lid, at + Offset(h * 0.15f, -h * 0.19f)); drawCircle(ground, h * 0.075f * lid, at + Offset(-h * 0.16f, h * 0.19f)) } }
        4 -> drawArc(colour, 200f, 140f, false, Offset(at.x - h * 0.42f, at.y - h * 0.26f), Size(h * 0.84f, h * 0.84f * maxOf(lid, 0.35f)), style = Stroke(h * 0.19f, cap = StrokeCap.Round))
        5 -> rotate(-12f * outer, c) {
            val almond = Path().apply { val (w, v) = h * 0.56f to h * 0.52f * open; moveTo(c.x - w, c.y); quadraticTo(c.x, c.y - v * 1.75f, c.x + w, c.y); quadraticTo(c.x, c.y + v * 1.75f, c.x - w, c.y); close() }
            drawPath(almond, colour)
            clipPath(almond) { oval(c + Offset(look.x * h * 0.16f, 0f), h * 0.20f, h * 0.92f, ground) }
        }
        6 -> { block(at, h * 0.86f, h * 0.80f * open, h * 0.16f); if (lid > 0.4f) drawRect(ground, Offset(at.x - h * 0.24f + look.x * h * 0.10f, at.y - h * 0.09f), Size(h * 0.48f, h * 0.18f)) }
        else -> block(at, h * 0.60f, h * open, h * 0.30f)
    }
}

/** An iris around the camera, which looks out of it. */
private fun DrawScope.iris(c: Offset, radius: Float, colour: Color, lid: Float) {
    val wide = 3.dp.toPx()
    val r = radius + wide / 2 + 1.2.dp.toPx()
    val gap = 84f * (1 - lid)
    drawArc(colour, 270f + gap, 180f - 2 * gap, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(wide, cap = StrokeCap.Round))
    drawArc(colour, 90f + gap, 180f - 2 * gap, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(wide, cap = StrokeCap.Round))
}

/** It blinks and looks about, now and then and not all the time: between two looks nothing is drawn at all. At night it is sleepy. */
@Composable
fun Eyes(store: Store, skin: Skin, hole: Hole, alive: Boolean, modifier: Modifier = Modifier) {
    val shape = store.int("notch_eyes", 0)
    val colour = eyesColour(store, skin)
    val look = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    fun rest() = if (LocalTime.now().hour.let { it >= 23 || it < 6 }) 0.55f else 1f
    val lid = remember { Animatable(rest()) }
    if (alive && ValueAnimator.areAnimatorsEnabled()) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(Random.nextLong(2600, 6800))
                repeat(if (Random.nextInt(5) == 0) 2 else 1) { lid.animateTo(0f, tween(75)); lid.animateTo(rest(), tween(130)) }
            }
        }
        LaunchedEffect(Unit) {
            while (true) {
                delay(Random.nextLong(3000, 8000))
                launch { look.animateTo(if (Random.nextInt(3) == 0) Offset.Zero else Offset(Random.nextFloat() * 2 - 1, Random.nextFloat() * 1.6f - 0.6f), tween(240)) }
            }
        }
    }
    val ground = lerp(skin.fill.first(), skin.fill.last(), 0.5f).copy(alpha = 1f)
    Canvas(modifier.fillMaxSize()) {
        val c = Offset(hole.x, hole.y)
        if (shape == ONE_EYE) return@Canvas iris(c, hole.radius, colour, lid.value)
        val side = hole.radius + 5.dp.toPx() + (EYE.toPx() - 5.dp.toPx()) / 2
        for (s in listOf(-1f, 1f)) eye(shape, c + Offset(s * side, 0f), 15.dp.toPx(), colour, ground, look.value, lid.value, s)
    }
}

/** Two small facts beside the camera. */
@Composable
fun Facts(store: Store, state: NotchState, hole: Hole, pill: Float, wing: Dp, modifier: Modifier = Modifier) = with(LocalDensity.current) {
    val middle = (hole.radius + 5.dp.toPx()).toDp() * 2
    val width = wing * 2 + middle
    Row(modifier.absoluteOffset { IntOffset((hole.x - width.toPx() / 2).toInt(), (hole.y - pill).toInt()) }.size(width, pill.toDp() * 2), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(wing).padding(start = 4.dp), Alignment.Center) { FactOf(store, state, fact(store, true)) }
        Spacer(Modifier.width(middle))
        Box(Modifier.width(wing).padding(end = 4.dp), Alignment.Center) { FactOf(store, state, fact(store, false)) }
    }
}

@Composable
private fun FactOf(store: Store, state: NotchState, kind: String) {
    val g = LocalGlass.current
    when (kind) {
        "date" -> Tiny("${store.today().dayOfMonth}")
        "hijri" -> Tiny("${HijrahDate.from(store.today().plusDays(store.int("hijri_shift", 0).toLong())).get(ChronoField.DAY_OF_MONTH)}", g.gold)
        "prayer" -> state.prayer?.let { Tiny(store.clock(it.at, false)) }
        "battery" -> Tiny(if (state.power.percent < 100) "${state.power.percent}%" else "100", if (state.power.percent <= 15) g.bad else g.text)
        "weather" -> Forecast.now(store)?.let { Tiny(degrees(store, it.degrees)) }
        "tasks" -> Everyday.tasks(store).count { !it.done }.let { n -> if (n == 0) Mark("check", g.good, 17.dp) else Tiny("$n") }
        "water" -> Ring(Everyday.drunk(store) / Everyday.goal(store).toFloat(), Color(0xFF3FA9F0), 19.dp, 2.8.dp)
    }
}

@Composable
private fun Tiny(text: String, colour: Color = LocalGlass.current.text) = Text(text, color = colour, fontSize = with(LocalDensity.current) { 13.dp.toSp() }, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)

// ---------- The light on its edge ----------

/** Kept as "notch_edge". */
val NOTCH_EDGES = listOf("بيدور" to "Runs round", "ضوين" to "Two lights", "بينبض" to "Pulse", "بيومض" to "Flash")

/** How long one round takes: calm, usual, fast. */
fun edgeTime(store: Store) = when (store.int("notch_edge_speed", 2)) { 1 -> 2500; 3 -> 950; else -> 1500 }

private val glow = android.graphics.Paint().apply { isAntiAlias = true; style = android.graphics.Paint.Style.STROKE }

/** The whole edge lit at once, as brightly as [strength] says. */
fun DrawScope.shine(path: Path, colour: Color, dark: Boolean, strength: Float) {
    if (strength <= 0.01f) return
    glow.strokeWidth = 2.2.dp.toPx()
    glow.color = colour.copy(alpha = 0.75f * strength).toArgb()
    glow.setShadowLayer(11.dp.toPx(), 0f, 0f, colour.copy(alpha = strength).toArgb())
    drawContext.canvas.nativeCanvas.drawPath(path.asAndroidPath(), glow)
    drawPath(path, lerp(colour, Color.White, if (dark) 0.6f else 0.2f).copy(alpha = 0.85f * strength), style = Stroke(1.2.dp.toPx()))
}
