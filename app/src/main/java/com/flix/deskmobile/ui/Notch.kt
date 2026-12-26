package com.flix.deskmobile.ui

import android.content.SharedPreferences
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.RoundedCorner
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.flix.deskmobile.Store
import com.flix.deskmobile.notch.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------- Styles ----------

/** Kept as "notch_style". Glass takes the page's mode, black is the hole itself grown larger, the last wears the app's gold. */
val NOTCH_STYLES = listOf("زجاج" to "Glass", "أسود" to "Black", "ملوّن" to "Tinted", "زخرفة" to "Ornament")
const val NOTCH_BLACK = 1
const val NOTCH_TINTED = 2
const val NOTCH_GOLD = 3

/** The least and the usual of "notch_alpha": below it writing could drown in what lies behind. */
const val NOTCH_LEAST = 82
const val NOTCH_USUAL = 88

/**
 * A style in its colours: [g] for what is written on it and for filled buttons, [fine] for thin marks like the dots or
 * the timer's ring, which need more contrast than a button does. The rest is the glass itself.
 */
class Skin(val style: Int, val g: Glass, val fine: Color, val fill: List<Color>, val edge: List<Color>, val light: Color, val sheen: Float)

val LocalSkin = staticCompositionLocalOf<Skin> { error("Only inside Notchi") }

private fun apart(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)

/** A chosen colour, moved toward [to] only as far as it takes to be seen on [ground]. */
private fun seen(colour: Color, ground: Color, to: Color, least: Float) = (0..25).map { lerp(colour, to, it * 0.04f) }.first { apart(it, ground) >= least }

fun skin(store: Store, system: Boolean, style: Int = store.int("notch_style", 0)): Skin {
    val dark = when (store.int("theme", 0)) { 1 -> false; 2 -> true; else -> system }
    val colour = Color(store.int("notch_color", store.int("accent", ACCENT.toInt())))
    val solid = store.int("notch_alpha", NOTCH_USUAL).coerceIn(NOTCH_LEAST, 100) / 100f
    val firm = minOf(1f, solid + 0.07f)
    val white = Color.White
    val night = Color(0xFF0A0D14)
    /** [ground] is where marks are hardest to see; [accent] is moved for them, and for buttons only if they would vanish. */
    fun of(accent: Color, ground: Color, fill: List<Color>, edge: List<Color>, light: Color, sheen: Float = if (ground.luminance() < 0.3f) 0.11f else 0.55f, quiet: Float = 0.72f): Skin {
        val deep = ground.luminance() < 0.3f
        val to = if (deep) white else Color.Black
        // The shine makes dark glass a little lighter than its colour says.
        val lit = if (deep) lerp(ground, white, sheen) else ground
        return Skin(style, Glass(seen(accent, ground, to, 1.9f), deep, quiet), seen(accent, lit, to, 3.2f), fill, edge, light, sheen)
    }
    return when (style) {
        // As black as the hole, which is lost in it.
        NOTCH_BLACK -> of(colour, Color.Black, listOf(Color.Black, Color.Black),
            listOf(colour.copy(alpha = 0.85f), colour.copy(alpha = 0.22f), colour.copy(alpha = 0.55f)), Color.Transparent, 0f)
        NOTCH_TINTED -> if (dark) {
            // As much of the colour as white writing can stand, which is less of yellow than of blue.
            val much = (34 downTo 10 step 2).first { lerp(night, colour, it / 100f).luminance() < 0.055f || it == 10 } / 100f
            val top = lerp(night, colour, much)
            of(lerp(colour, white, 0.28f), top, listOf(top.copy(alpha = solid), lerp(night, colour, much * 0.47f).copy(alpha = firm)),
                listOf(lerp(colour, white, 0.65f).copy(alpha = 0.9f), colour.copy(alpha = 0.30f), lerp(colour, white, 0.4f).copy(alpha = 0.5f)), lerp(colour, white, 0.2f).copy(alpha = 0.12f), 0.08f, 0.80f)
        } else {
            val much = (36 downTo 8 step 2).first { lerp(white, colour, it / 100f).luminance() > 0.66f || it == 8 } / 100f
            val low = lerp(white, colour, much)
            of(colour, low, listOf(lerp(white, colour, much * 0.6f).copy(alpha = firm), low.copy(alpha = firm)),
                listOf(white, colour.copy(alpha = 0.35f), white.copy(alpha = 0.8f)), white.copy(alpha = 0.55f))
        }
        NOTCH_GOLD -> if (dark) of(Color(0xFFE3C27A), Color(0xFF1A2648), listOf(Color(0xFA1A2648), Color(0xFA0A1022)),
                listOf(Color(0xFFF6E3B0), Color(0xFF8C6A2A), Color(0xFFE3C27A)), Color(0xFFE3C27A).copy(alpha = 0.20f))
            else of(Color(0xFF8A6014), Color(0xFFF4E9D2), listOf(Color(0xFAFFFCF4), Color(0xFAF4E9D2)),
                listOf(Color(0xFFE6C98A), Color(0xFF9A7430), Color(0xFFDDB968)), Color(0xFFE3B565).copy(alpha = 0.28f))
        // The navy of the app's own cards.
        else -> if (dark) of(colour, Color(0xFF26324A), listOf(Color(0xFF26324A).copy(alpha = solid), Color(0xFF0D1424).copy(alpha = firm)),
                listOf(white.copy(alpha = 0.62f), white.copy(alpha = 0.12f), white.copy(alpha = 0.30f)), colour.copy(alpha = 0.10f))
            else of(colour, Color(0xFFF3EEE4), listOf(white.copy(alpha = firm), Color(0xFFF3EEE4).copy(alpha = solid)),
                listOf(white, white.copy(alpha = 0.55f), Color(0xFFFFFAF0)), Color(0xFFE3B565).copy(alpha = 0.26f))
    }
}

// ---------- Outline ----------

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * The outline of the glass, measured from the middle of the hole. As long as [down] stays above [shoulder] it is the pill.
 * Below that the glass has run out of the pill into a body: the pill is its neck, and two hollow curves lead from one
 * into the other. So nothing wide ever lies under the status bar, whose clock and signs are drawn over every window.
 */
class Outline(private val hole: Hole, sides: Offset, private val half: Float, private val up: Float, private val down: Float, private val shoulder: Float, private val round: Float, d: Density) {
    private val curve = d.run { 16.dp.toPx() }
    /** 0 as a pill, 1 once the body hangs below it. The body's width comes with it, so it neither appears nor goes at once. */
    val flow = ((down - shoulder) / (curve * 2.5f)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    val bounds = Rect(hole.x + minOf(-half, mix(-half, sides.x, flow)), hole.y - up, hole.x + maxOf(half, mix(half, sides.y, flow)), hole.y + down)
    /** The upper edge on which light falls: that of the pill, then that of the body. */
    val brow = hole.y + mix(-up, shoulder, flow)

    /** Two plain shapes that together are nearly the outline, for the shadow: a phone casts those much faster. */
    fun parts(draw: (Rect, Float) -> Unit) {
        fun one(r: Rect, foot: Float) {
            // Where the real corners are rounder than a plain shape can be, it draws back a little, or its own would stick out.
            val own = minOf(foot, r.height / 2, r.width / 2)
            draw(r.deflate((foot - own) * 0.32f), own)
        }
        one(Rect(hole.x - half, bounds.top, hole.x + half, hole.y + if (flow > 0f) maxOf(up, shoulder - curve * 1.5f * (1 - flow)) else down), if (flow > 0f) minOf(half, up) else minOf(half, down, round))
        if (flow > 0f) one(Rect(bounds.left, hole.y + shoulder, bounds.right, bounds.bottom), round)
    }

    /** [inset] draws it that much further in. */
    fun trace(path: Path, inset: Float = 0f) {
        path.reset()
        val a = hole.x - half + inset
        val b = hole.x + half - inset
        val top = bounds.top + inset
        val low = bounds.bottom - inset
        val dome = minOf((b - a) / 2, up - inset)
        val foot = minOf((b - a) / 2, down - inset, round - inset)
        if (flow == 0f) return path.addRoundRect(RoundRect(a, top, b, low, CornerRadius(dome), CornerRadius(dome), CornerRadius(foot), CornerRadius(foot)))
        val l = bounds.left + inset
        val r = bounds.right - inset
        val t = hole.y + shoulder + inset
        fun hollow(free: Float) = minOf(curve + inset, free * 0.45f, t - hole.y)
        fun most(free: Float) = minOf(round - inset, free - hollow(free), (low - t) / 2)
        // While the body is only just coming out it still has the pill's round foot.
        fun corner(free: Float): Float { val left = 1f - (free / (curve * 0.75f)).coerceIn(0f, 1f); return minOf(mix(round - inset, foot, left), low - t - most(free) + foot * left * left) }
        fun crown(free: Float) = minOf(most(free), low - t - corner(free)).coerceAtLeast(0f)
        val (fl, fr) = hollow(a - l) to hollow(r - b)
        val (tl, tr) = crown(a - l) to crown(r - b)
        val (cl, cr) = corner(a - l) to corner(r - b)
        path.moveTo(a, top + dome)
        path.arcTo(Rect(a, top, a + 2 * dome, top + 2 * dome), 180f, 90f, false)
        path.arcTo(Rect(b - 2 * dome, top, b, top + 2 * dome), 270f, 90f, false)
        path.arcTo(Rect(b, t - 2 * fr, b + 2 * fr, t), 180f, -90f, false)
        path.arcTo(Rect(r - 2 * tr, t, r, t + 2 * tr), 270f, 90f, false)
        path.arcTo(Rect(r - 2 * cr, low - 2 * cr, r, low), 0f, 90f, false)
        path.arcTo(Rect(l, low - 2 * cl, l + 2 * cl, low), 90f, 90f, false)
        path.arcTo(Rect(l, t, l + 2 * tl, t + 2 * tl), 180f, 90f, false)
        path.arcTo(Rect(a - 2 * fl, t - 2 * fl, a, t), 90f, -90f, false)
        path.close()
    }
}

/** How far below the middle of the hole a body begins: a little under the status bar, or as good as that when [bar] is not known. */
fun Density.shoulder(hole: Hole, bar: Float) = if (bar > 0f) maxOf(bar + 4.dp.toPx() - hole.y, hole.radius + 9.dp.toPx()) else hole.radius + 13.dp.toPx()

/** The glass sits a little higher than the camera, as far as it still closes around it below and stays off the screen's edge. */
fun Density.raised(hole: Hole) = hole.copy(y = hole.y - minOf(3.dp.toPx(), hole.y - hole.radius - 7.dp.toPx()).coerceAtLeast(0f))

/** Half the width of the resting pill, and so of the neck. */
fun Density.neck(hole: Hole) = hole.radius + 8.dp.toPx()

private val halo = android.graphics.Paint().apply { isAntiAlias = true; style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND }

private val shade = android.graphics.Paint().apply { isAntiAlias = true }

/**
 * The glass: a soft shadow, the colour, a light that falls in from the upper corner and a shine along the top.
 * Nothing behind an overlay can be blurred, so the colour is what keeps the writing clear.
 */
fun DrawScope.notchBody(skin: Skin, o: Outline, path: Path, english: Boolean) {
    val r = o.bounds
    drawIntoCanvas { c ->
        // Only around it: seen through the glass a shadow would look like dirt.
        c.nativeCanvas.save()
        c.nativeCanvas.clipOutPath(path.asAndroidPath())
        shade.setShadowLayer(lerp(8.dp, 20.dp, o.flow).toPx(), 0f, lerp(2.dp, 8.dp, o.flow).toPx(), Color.Black.copy(alpha = if (skin.g.dark) 0.45f else 0.30f).toArgb())
        o.parts { p, round -> c.nativeCanvas.drawRoundRect(p.left, p.top, p.right, p.bottom, round, round, shade) }
        c.nativeCanvas.restore()
    }
    // The body carries much more writing than the pill, so hardly anything of what lies behind comes through it.
    drawPath(path, Brush.verticalGradient(skin.fill.map { it.copy(alpha = mix(it.alpha, maxOf(it.alpha, 0.98f), o.flow)) }, r.top, r.bottom))
    if (skin.light.alpha > 0f) drawPath(path, Brush.radialGradient(listOf(skin.light, Color.Transparent), Offset(if (english) r.left else r.right, o.brow), maxOf(r.width * 0.75f, 1f)))
    if (skin.sheen > 0f) drawPath(path, Brush.verticalGradient(listOf(Color.White.copy(alpha = skin.sheen), Color.Transparent), o.brow, o.brow + minOf(r.height * 0.55f, 60.dp.toPx())))
}

/**
 * A small handle below the status bar: the bar keeps every touch in its strip, also those on the pill, so this is the place
 * to touch. Light with a thin dark rim, as nobody knows what lies behind it. [grown] makes it answer a finger.
 */
fun DrawScope.handle(x: Float, y: Float, alpha: Float, grown: Float = 0f) {
    val w = 28.dp.toPx() + grown * 4
    val h = 4.dp.toPx() + grown / 2
    val rim = 1.dp.toPx()
    drawRoundRect(Color.Black.copy(alpha = 0.45f * alpha), Offset(x - w / 2 - rim, y - rim), Size(w + 2 * rim, h + 2 * rim), CornerRadius(h))
    drawRoundRect(Color.White.copy(alpha = 0.92f * alpha), Offset(x - w / 2, y), Size(w, h), CornerRadius(h / 2))
}

/** The lit edge, laid over whatever is inside. */
fun DrawScope.notchEdge(skin: Skin, o: Outline, path: Path) {
    // On a white page the light glass needs a line of its own.
    if (!skin.g.dark) drawPath(path, Color(0xFF6B5A3A).copy(alpha = 0.50f), style = Stroke(1.6.dp.toPx()))
    drawPath(path, Brush.linearGradient(skin.edge, o.bounds.topLeft, o.bounds.bottomRight), style = Stroke(if (skin.style == NOTCH_GOLD) 1.6.dp.toPx() else 1.dp.toPx()))
    // Ornament has a second, finer frame, as the pages of a mushaf do.
    if (skin.style == NOTCH_GOLD && o.flow > 0f) drawPath(Path().also { o.trace(it, 3.5.dp.toPx()) }, skin.g.accent.copy(alpha = 0.45f * o.flow), style = Stroke(0.7.dp.toPx()))
}

/** Notchi's way of greeting: a light runs once around its edge. [at] goes from 0 to 1. */
private fun DrawScope.comet(path: Path, colour: Color, dark: Boolean, at: Float, ahead: Float = 0f) {
    val way = PathMeasure().apply { setPath(path, true) }
    val all = way.length
    val head = (0.2f + ahead + at * 1.2f) * all % all
    val strength = sin(PI * at).toFloat().coerceIn(0f, 1f)
    // On light glass white would not be a light but a gap.
    val white = if (dark) 0.75f else 0.25f
    // Ever shorter strokes that all end at its head: they add up to a tail without seams.
    val steps = 14
    for (k in 0 until steps) {
        val tail = head - all * 0.30f * (1f - k / steps.toFloat())
        val piece = Path()
        if (tail < 0) { way.getSegment(tail + all, all, piece, true); way.getSegment(0f, head, piece, true) } else way.getSegment(tail, head, piece, true)
        if (k % 4 == 1) {
            halo.strokeWidth = 2.dp.toPx()
            halo.color = colour.copy(alpha = strength * 0.30f).toArgb()
            halo.setShadowLayer(9.dp.toPx(), 0f, 0f, colour.toArgb())
            drawIntoCanvas { it.nativeCanvas.drawPath(piece.asAndroidPath(), halo) }
        }
        drawPath(piece, lerp(colour, Color.White, white * k / steps).copy(alpha = strength * 0.17f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
    val spot = way.getPosition(head)
    drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = strength * 0.75f), colour.copy(alpha = strength * 0.22f), Color.Transparent), spot, 10.dp.toPx()), 10.dp.toPx(), spot)
    drawCircle(lerp(colour, Color.White, white).copy(alpha = strength), 1.5.dp.toPx(), spot)
}

/** One round of the light in the chosen way. */
private fun DrawScope.light(shape: Int, path: Path, colour: Color, dark: Boolean, at: Float) = when (shape) {
    1 -> { comet(path, colour, dark, at); comet(path, colour, dark, at, 0.5f) }
    2 -> shine(path, colour, dark, sin(PI * (at * 2 % 1f)).toFloat())
    3 -> shine(path, colour, dark, if ((at * 6).toInt() % 2 == 0 && at < 1f) 1f - at * 6 % 1f * 0.5f else 0f)
    else -> comet(path, colour, dark, at)
}

// ---------- What is shown ----------

/** The pages that are on, in the person's order. */
fun notchPages(store: Store): List<NotchPage> = notchOrder(store).filter { it.on(store) }

fun notchOrder(store: Store): List<NotchPage> {
    val kept = store.string("notch_order", "").split(',').mapNotNull { n -> NotchPage.entries.find { it.name == n } }
    return (kept + NotchPage.entries).distinct()
}

/** A prayer this close shows itself on the closed shape. */
private const val NEAR = 30L

/** How long a phone on its charger is news, and how long a song that was paused may be wanted again. */
private const val PLUGGED = 10_000L
private const val PAUSED = 300_000L

/**
 * What is going on, first what one is waiting for: a prayer that is about to come in, then the timer;
 * music is heard anyway, and a phone on its charger can wait.
 */
@Composable
private fun going(state: NotchState): List<NotchPage> {
    val minutes = minutesTo(state.prayer)
    val plugged = state.power.charging && state.power.percent < 100
    val news = remember(plugged) { mutableStateOf(plugged) }
    LaunchedEffect(plugged) { if (plugged) { delay(PLUGGED); news.value = false } }
    val song = state.song
    fun rest() = if (song == null || song.playing) 0 else song.at + PAUSED - SystemClock.elapsedRealtime()
    val resting = remember(song) { mutableStateOf(rest() > 0) }
    LaunchedEffect(song) { if (resting.value) { delay(rest()); resting.value = false } }
    return buildList {
        if (minutes != null && minutes <= 10) add(NotchPage.PRAYER)
        if (state.timer != null) add(NotchPage.TIMER)
        if (song?.playing == true) add(NotchPage.MUSIC)
        if (minutes != null && minutes in 11..NEAR) add(NotchPage.PRAYER)
        if (news.value) add(NotchPage.BATTERY)
        if (resting.value) add(NotchPage.MUSIC)
        // No longer news, but beside something else one can still swipe to it.
        if (plugged && !news.value && isNotEmpty()) add(NotchPage.BATTERY)
    }
}

private fun pageOf(e: NotchEvent): NotchPage? = when (e) {
    is NotchEvent.Charging, is NotchEvent.BatteryLow -> NotchPage.BATTERY
    is NotchEvent.NewNote -> NotchPage.NOTES
    is NotchEvent.NewSong -> NotchPage.MUSIC
    is NotchEvent.PrayerSoon -> NotchPage.PRAYER
    NotchEvent.TimerDone -> NotchPage.TIMER
    is NotchEvent.Dhikr -> NotchPage.DHIKR
    is NotchEvent.Water -> NotchPage.WATER
    is NotchEvent.Remind -> NotchPage.REMIND
    is NotchEvent.Headset -> null
}

/** Any change of a setting; an overlay has no page around it that would tell. */
@Composable
fun settingsVersion(store: Store): Int {
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> version++ }
        store.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { store.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return version
}

// ---------- Notchi ----------

/** What a greeting is about; without an event Notchi introduces itself. */
private data class Say(val event: NotchEvent?)

private enum class Mode { IDLE, BUSY, GREET, OPEN }

/** What moves, measured from the middle of the hole, so a window that moves or grows does not disturb it. */
private class Form(half: Float, up: Float, down: Float) {
    val half = Animatable(half)
    val sides = Animatable(Offset(-half, half), Offset.VectorConverter)
    val up = Animatable(up)
    val down = Animatable(down)
    val swell = Animatable(0f)
    fun outline(h: Hole, shoulder: Float, round: Float, d: Density) = swell.value.let { Outline(h, sides.value, half.value + it, up.value + it, down.value + it, shoulder, round, d) }
}

private val WING = 42.dp
/** The row of page symbols, each as large as a finger. */
private val MARKS = 48.dp
/** Between the body's upper edge and its pages, which add as much again. */
private val HEAD = 8.dp

/**
 * The glass around the camera. [bar] is the height of the status bar in pixels, 0 when it is not known.
 * [guide] explains itself on first use, which only the real one should.
 * [onRoom] tells the window which part of the drawing is needed, in its own pixels:
 * first enough for the way there, then only what is left at the end.
 */
@Composable
fun Notch(
    store: Store, state: NotchState, event: NotchEvent?, open: Boolean, hole: Hole, actions: NotchActions,
    onOpen: () -> Unit, onClose: () -> Unit, bar: Float = 0f, guide: Boolean = true, onRoom: (Rect) -> Unit = {},
) {
    val version = settingsVersion(store)
    val system = isSystemInDarkTheme()
    val skin = remember(version, system) { skin(store, system) }
    CompositionLocalProvider(
        LocalSkin provides skin, LocalGlass provides skin.g, LocalContentColor provides skin.g.text,
        LocalLayoutDirection provides if (store.english) LayoutDirection.Ltr else LayoutDirection.Rtl,
    ) { Body(store, remember(version) { notchPages(store) }, skin, state, event, open, hole, bar, guide, actions, onOpen, onClose, onRoom) }
}

@Composable
private fun Body(
    store: Store, pages: List<NotchPage>, skin: Skin, state: NotchState, event: NotchEvent?, open: Boolean, hole: Hole, bar: Float, guide: Boolean,
    actions: NotchActions, onOpen: () -> Unit, onClose: () -> Unit, onRoom: (Rect) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize(), AbsoluteAlignment.TopLeft) {
    val density = LocalDensity.current
    val view = LocalView.current
    val going = going(state).filter { it in pages }
    // Chosen with a swipe; it stays until that thing is over.
    var picked by remember { mutableStateOf<NotchPage?>(null) }
    val busy = picked?.takeIf { it in going } ?: going.firstOrNull()

    var greeted by remember { mutableStateOf<NotchEvent?>(null) }
    LaunchedEffect(event) {
        // A dhikr does not push away what is being said already.
        if (event != null && (pageOf(event) == null || pageOf(event) in pages) && (event !is NotchEvent.Dhikr || greeted == null)) greeted = event
    }
    LaunchedEffect(greeted) {
        val long = store.int("notch_seconds", 5) * 1000L
        if (greeted != null) { delay(when (greeted) { is NotchEvent.PrayerSoon -> maxOf(long, 7000); is NotchEvent.Remind -> maxOf(long, 10_000); else -> long }); greeted = null }
    }
    // A timer that rings is not over with a greeting: that one stays until somebody stops it.
    val ringing = state.ringing && NotchPage.TIMER in pages
    LaunchedEffect(ringing) { if (!ringing && greeted == NotchEvent.TimerDone) greeted = null }
    // Until it has been opened for the first time it says how, and that time also how to go on.
    var learning by remember { mutableStateOf(false) }
    var waved by remember { mutableStateOf(false) }
    val new = guide && !store.bool("notch_met", false)
    LaunchedEffect(open) { if (!open) learning = false else if (new) { learning = true; store.set("notch_met", true) } }
    val greeting = when { ringing -> Say(NotchEvent.TimerDone); greeted != null -> Say(greeted); new && !waved && pages.isNotEmpty() -> Say(null); else -> null }

    val mode = when { open && pages.isNotEmpty() -> Mode.OPEN; greeting != null -> Mode.GREET; busy != null -> Mode.BUSY; else -> Mode.IDLE }
    // What fades out is still drawn, so the last of each is kept.
    val lastGreeting = remember { arrayOfNulls<Say>(1) }.also { if (greeting != null) it[0] = greeting }[0]
    val lastBusy = remember { arrayOfNulls<NotchPage>(1) }.also { if (busy != null) it[0] = busy }[0]

    // ---------- Shape ----------
    val wide = constraints.maxWidth.toFloat()
    val most = constraints.maxHeight
    val shoulder = density.shoulder(hole, bar)
    val calm = with(density) { hole.radius + 5.dp.toPx() }
    val pill = with(density) { minOf(hole.radius + 7.dp.toPx(), hole.y - 2.dp.toPx()) }
    val neck = density.neck(hole)
    /** What the resting shape shows, and how much room that takes beside the camera. */
    val rests = store.int("notch_closed", NOTHING)
    val beside = when { rests == EYES && store.int("notch_eyes", 0) != ONE_EYE -> EYE; rests == FACTS -> WING; else -> 0.dp }
    // The corners sit in those of the screen.
    val round = with(density) { remember(view) { view.display?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius }.let { if (it == null || it == 0) 34.dp.toPx() else (it - 8.dp.toPx()).coerceIn(24.dp.toPx(), 44.dp.toPx()) } }
    /** Centred on the hole, but never over the side of the screen. */
    fun spread(width: Dp): Offset = with(density) {
        val edge = 8.dp.toPx()
        val w = minOf(width.toPx(), wide - 2 * edge)
        val left = (hole.x - w / 2).coerceIn(edge, maxOf(edge, wide - edge - w)) - hole.x
        Offset(left, left + w)
    }
    val card = spread(400.dp)
    val opening = mode == Mode.OPEN
    val sides = when (mode) {
        Mode.OPEN -> card
        // Names and a button need more room than a number.
        Mode.GREET -> spread((if (ringing || greeting?.event is NotchEvent.NewNote || greeting?.event is NotchEvent.NewSong) 336.dp else if (greeting?.event is NotchEvent.Dhikr || greeting?.event is NotchEvent.Remind) 372.dp else 280.dp) * density.fontScale.coerceIn(1f, 1.4f))
        else -> Offset(-neck, neck)
    }
    val still = mode == Mode.IDLE && beside > 0.dp
    val half = if (mode == Mode.BUSY) with(density) { calm + WING.toPx() } else if (still) with(density) { calm + beside.toPx() } else neck
    val up = if (mode == Mode.BUSY || still) pill else calm
    val down = when (mode) { Mode.IDLE -> if (still) pill else calm; Mode.BUSY -> pill; else -> shoulder + with(density) { greeting().toPx() } }
    val form = remember { Form(half, up, down.takeIf { sides.y == neck } ?: calm) }
    // The place to touch while closed: wider than the small pill, and down to where the status bar no longer takes the touches.
    val strip = if (bar > 0f) bar else hole.y + shoulder - with(density) { 4.dp.toPx() }
    val tall = with(density) { maxOf(48.dp.toPx(), hole.y + down, strip + 24.dp.toPx()) }
    val zone = with(density) { Offset(minOf(sides.x, -half - 8.dp.toPx(), -36.dp.toPx()), maxOf(sides.y, half + 8.dp.toPx(), 36.dp.toPx())) }
    LaunchedEffect(sides, half, down, mode, hole, tall) {
        // Room for the shadow. While closed the window takes back all of it that is not needed, so it is always the same.
        val margin = with(density) { 26.dp.toPx() }
        val goal = Rect(hole.x + minOf(sides.x, -half) - margin, 0f, hole.x + maxOf(sides.y, half) + margin, if (opening) most.toFloat() else maxOf(tall, hole.y + down + margin))
        val now = form.outline(hole, shoulder, round, density).bounds.inflate(margin)
        onRoom(Rect(minOf(now.left, goal.left), 0f, maxOf(now.right, goal.right), maxOf(now.bottom, goal.bottom)))
        // Down first and then to the sides, as a drop does; back in it is the sides that go first.
        // Each is done as soon as less than a pixel is left: until then the window stays large and holds back touches.
        val near = Offset(1f, 1f)
        val side = launch { form.sides.animateTo(sides, if (sides.y > neck) spring(0.80f, 330f, near) else spring(1f, 700f, near)) }
        launch { form.half.animateTo(half, spring(0.86f, 480f)) }
        launch { form.up.animateTo(up, spring(0.9f, 400f)) }
        // The card's own height is known only to its pages.
        val fall = if (opening) null else launch { form.down.animateTo(down, spring(0.86f, if (sides.y > neck) 420f else 340f, 1f)) }
        side.join(); fall?.join()
        if (!opening) onRoom(goal)
    }

    // ---------- Contents ----------
    val change = updateTransition(mode, "notch")
    @Composable fun shown(m: Mode) = change.animateFloat({ if (targetState == m) tween(210, 60) else tween(110) }, "$m") { if (it == m) 1f else 0f }
    val busyAlpha = shown(Mode.BUSY)
    val greetAlpha = shown(Mode.GREET)
    val cardAlpha = shown(Mode.OPEN)
    val run = remember { Animatable(1f) }
    LaunchedEffect(greeting) {
        val lit = store.bool("notch_edge_on", true) && (greeting?.event !is NotchEvent.NewSong || store.int("notch_edge_music", 1) > 0)
        if (greeting != null && (lit || ringing)) do { run.snapTo(0f); run.animateTo(1f, tween(edgeTime(store), 120, if (store.int("notch_edge", 0) < 2) FastOutSlowInEasing else LinearEasing)); delay(900) } while (ringing)
        // Stopped half way round, or the light would stand still there.
        else run.snapTo(1f)
    }
    // Not the scope of the closed shape's touches: opening ends that one, and the card would stay built for good.
    val scope = rememberCoroutineScope()
    // Round and round as long as the song plays, for those who want it. Thirty pictures a second are enough for that.
    val dances = mode == Mode.BUSY && busy == NotchPage.MUSIC && state.song?.playing == true && store.bool("notch_edge_on", true) && store.int("notch_edge_music", 1) == 2
    LaunchedEffect(dances) {
        if (!dances) return@LaunchedEffect
        val round = edgeTime(store) * 1.8f
        val begun = SystemClock.uptimeMillis()
        try { while (true) { withFrameNanos { }; run.snapTo((SystemClock.uptimeMillis() - begun) % round.toLong() / round); delay(26) } } finally { scope.launch { run.snapTo(1f) } }
    }
    val showBusy by remember { derivedStateOf { busyAlpha.value > 0f } }
    val showGreet by remember { derivedStateOf { greetAlpha.value > 0f } }
    val showCard by remember { derivedStateOf { cardAlpha.value > 0f } }
    // Built, still unseen, while the finger is coming down, so that the first pictures of the growing are not held up by it.
    var coming by remember { mutableStateOf(false) }
    val idle = shown(Mode.IDLE)
    val showIdle by remember { derivedStateOf { idle.value > 0f } }
    val waiting = state.notes.isNotEmpty() && NotchPage.NOTES in pages

    val path = remember { Path() }
    val shape = store.int("notch_edge", 0)
    val own = store.int("notch_edge_color", 0)
    val glow = if (own != 0) Color(own) else if (dances) skin.fine else lastGreeting?.event?.let { colourOf(it, skin) } ?: skin.fine
    val dot = with(density) { if (beside > 0.dp) half - 7.dp.toPx() else hole.radius + 5.4.dp.toPx() }
    val dotUp = if (beside > 0.dp) with(density) { pill - 7.dp.toPx() } else 0f
    // Everything inside is laid out once at its final size and only uncovered, so no word moves while the glass grows.
    Box(Modifier.fillMaxSize().drawWithContent {
        val o = form.outline(hole, shoulder, round, density)
        o.trace(path)
        notchBody(skin, o, path, store.english)
        clipPath(path) { this@drawWithContent.drawContent() }
        notchEdge(skin, o, path)
        if (!open && o.flow < 1f) handle(hole.x, strip + 4.dp.toPx(), 1f - o.flow, form.swell.value)
        // Notifications are waiting: a dot beside the camera, and no more than that.
        if (waiting && idle.value > 0f) drawCircle(skin.g.accentText, 2.6.dp.toPx() * idle.value, Offset(hole.x + dot * if (store.english) 1 else -1, hole.y - dotUp))
        if (run.value < 1f) light(shape, path, glow, skin.g.dark, run.value)
    }, AbsoluteAlignment.TopLeft) {
        // Below the contents, so that a button on them is reached first.
        if (open) {
            val label = store.tr("إغلاق", "Close")
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onClose() } })
            with(density) { Box(Modifier.absoluteOffset { IntOffset((hole.x - neck).toInt(), 0) }.size(neck.toDp() * 2, (hole.y + shoulder).toDp()).semantics { contentDescription = label; role = Role.Button; onClick { onClose(); true } }) }
        } else Touch(
            store, state, greeting, busy, with(density) { Modifier.absoluteOffset { IntOffset((hole.x + zone.x).toInt(), bar.toInt()) }.size((zone.y - zone.x).toDp(), (tall - bar).toDp()) },
            onPress = { down ->
                scope.launch { form.swell.animateTo(if (down) with(density) { 2.5.dp.toPx() } else 0f, if (down) spring(0.6f, 900f) else spring(0.5f, 500f)) }
                if (down) coming = pages.isNotEmpty() else scope.launch { delay(300); coming = false }
            },
            onTap = { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); if (pages.isEmpty()) actions.openApp("notch") else onOpen() },
            onSide = { by -> if (going.size > 1) { picked = going[(going.indexOf(busy) + by + going.size) % going.size]; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } },
            // Pushed back up a greeting is done with, and so is the ringing.
            onUp = { if (ringing) actions.stopTimer(); if (greeting?.event == null) waved = true; greeted = null },
        )

        if (skin.style == NOTCH_GOLD) Ornament(skin, hole)

        if (rests != NOTHING && (mode == Mode.IDLE || showIdle)) Box(Modifier.graphicsLayer { alpha = idle.value }.clearAndSetSemantics { }) {
            if (rests == EYES) Eyes(store, skin, hole, mode == Mode.IDLE) else Facts(store, state, hole, pill, WING)
        }
        if (lastBusy != null && (mode == Mode.BUSY || showBusy)) Wings(
            store, state, lastBusy, hole, pill,
            Modifier.graphicsLayer { alpha = busyAlpha.value },
        )
        if (lastGreeting != null && (mode == Mode.GREET || showGreet)) {
            val at = remember(lastGreeting) { sides }
            Box(Modifier.absoluteOffset { IntOffset((hole.x + at.x).toInt(), (hole.y + shoulder).toInt()) }.size(with(density) { (at.y - at.x).toDp() }, density.greeting())
                .graphicsLayer { alpha = greetAlpha.value; val s = 0.94f + 0.06f * greetAlpha.value; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0.5f, 0f) }) {
                Greeting(store, lastGreeting.event, if (ringing) actions::stopTimer else null)
            }
        }
        if (opening || showCard || coming) {
            val start = remember { greeting?.event?.let(::pageOf) ?: busy ?: pages.firstOrNull() }
            if (pages.isNotEmpty()) OpenCard(
                store, state, pages, pages.indexOf(start).coerceAtLeast(0), form, opening, hole, shoulder, card, most, learning, actions, onClose,
                { low -> with(density) { 26.dp.toPx() }.let { onRoom(Rect(hole.x + card.x - it, 0f, hole.x + card.y + it, minOf(hole.y + low + it, most.toFloat()))) } },
                // As long as it is only being built it stands where no finger finds it.
                Modifier.absoluteOffset { IntOffset(if (opening || showCard) 0 else 100_000, 0) }.graphicsLayer { alpha = cardAlpha.value; val s = 0.92f + 0.08f * cardAlpha.value; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0.5f, 0f) },
            )
        }
    }
}

/** The fingers on the closed shape, and its words for those who have the screen read out. */
@Composable
private fun Touch(
    store: Store, state: NotchState, greeting: Say?, busy: NotchPage?, modifier: Modifier,
    onPress: (Boolean) -> Unit, onTap: () -> Unit, onSide: (Int) -> Unit, onUp: () -> Unit,
) {
    val press by rememberUpdatedState(onPress)
    val tap by rememberUpdatedState(onTap)
    val side by rememberUpdatedState(onSide)
    val up by rememberUpdatedState(onUp)
    val words = saying(store, state, greeting, busy)
    val label = store.tr("فتح", "Open")
    Box(modifier.semantics { contentDescription = words; role = Role.Button; onClick(label) { tap(); true } }
        .pointerInput(Unit) {
            detectTapGestures(onPress = {
                press(true)
                try { awaitRelease() } finally { press(false) }
            }) { tap() }
        }
        .pointerInput(Unit) {
            var way = Offset.Zero
            detectDragGestures({ way = Offset.Zero }, {
                val far = 18.dp.toPx()
                when {
                    abs(way.x) > abs(way.y) && abs(way.x) > far -> side(if ((way.x < 0) == store.english) 1 else -1)
                    way.y > far -> tap()
                    way.y < -far / 2 -> up()
                }
            }) { change, by -> change.consume(); way += by }
        })
}

@Composable
private fun saying(store: Store, state: NotchState, greeting: Say?, busy: NotchPage?): String {
    val (first, second) = if (greeting != null) words(store, greeting.event) else when (busy) {
        NotchPage.TIMER -> state.timer?.let { t -> clockOf(leftOf(t), up = true).let { Triple(if (t.left == null) store.tr("المؤقت", "Timer") else store.tr("المؤقت موقّف", "Timer paused"), store.tr("باقي $it", "$it left"), "") } }
        NotchPage.MUSIC -> state.song?.let { Triple(if (it.playing) store.tr("الموسيقى", "Music") else store.tr("الموسيقى موقّفة", "Music paused"), it.title, "") }
        NotchPage.PRAYER -> state.prayer?.let { p -> Triple(store.name(p.prayer, p.at.toLocalDate()), (minutesTo(p) ?: 0).let { if (it <= 0L) store.tr("هلق", "now") else store.tr("بعد ${minutesText(store, it)}", "in ${minutesText(store, it)}") }, "") }
        NotchPage.BATTERY -> Triple(store.tr("عم يشحن", "Charging"), "${state.power.percent}%", "")
        else -> null
    } ?: Triple(store.tr("نوتشي", "Notchi"), state.notes.size.let { if (it == 0 || !NotchPage.NOTES.on(store)) "" else store.tr("إشعارات: $it", "notifications: $it") }, "")
    return if (second.isEmpty()) first else "$first، $second"
}

/** The star pattern behind the ornament style, drawn once and kept as a picture. */
@Composable
private fun Ornament(skin: Skin, hole: Hole) = with(LocalDensity.current) {
    val w = 420.dp
    Box(Modifier.absoluteOffset { IntOffset((hole.x - w.toPx() / 2).toInt(), 0) }.requiredSize(w, 560.dp).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).girih(skin.g.accent.copy(alpha = if (skin.g.dark) 0.14f else 0.15f), 42.dp))
}

// ---------- Closed ----------

/** Something small on each side of the hole; between them nothing, for there is the camera. */
@Composable
fun Wings(store: Store, state: NotchState, page: NotchPage, hole: Hole, pill: Float, modifier: Modifier = Modifier) = with(LocalDensity.current) {
    val middle = (hole.radius + 5.dp.toPx()).toDp() * 2
    val width = WING * 2 + middle
    Box(modifier.absoluteOffset { IntOffset((hole.x - width.toPx() / 2).toInt(), (hole.y - pill).toInt()) }.size(width, pill.toDp() * 2).clearAndSetSemantics { }) {
        AnimatedContent(page, Modifier.fillMaxSize(), { (fadeIn(tween(220, 60)) + scaleIn(tween(220, 60), 0.8f)) togetherWith fadeOut(tween(100)) }, label = "wings") { p ->
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                // A little toward the round ends would leave their contents hanging outside.
                Box(Modifier.width(WING).padding(start = 5.dp), Alignment.Center) { Wing(store, state, p, true) }
                Spacer(Modifier.width(middle))
                Box(Modifier.width(WING).padding(end = 5.dp), Alignment.Center) { Wing(store, state, p, false) }
            }
        }
    }
}

@Composable
private fun Wing(store: Store, state: NotchState, page: NotchPage, first: Boolean) {
    val g = LocalGlass.current
    when (page) {
        NotchPage.MUSIC -> if (first) Crossfade(state.song?.cover, animationSpec = tween(400), label = "cover") { Cover(it, 21.dp, 6.dp) } else if (state.song?.playing == true) Bars(g.accentText) else Mark("pause", g.soft, 18.dp)
        NotchPage.TIMER -> state.timer?.let { t ->
            val left = leftOf(t)
            if (first) Ring(left.toFloat() / t.length, g.accentText, 19.dp, 2.6.dp)
            else Small(if (left >= 3600_000) store.tr("${left / 60_000} د", "${left / 60_000}m") else clockOf(left, up = true), if (t.left != null) g.soft else g.text)
        }
        NotchPage.PRAYER -> state.prayer?.let { next ->
            if (first) Mark(next.prayer.name, g.gold, 20.dp)
            else Small((minutesTo(next) ?: 0).let { if (it <= 0L) store.tr("هلق", "now") else store.tr("$it د", "$it min") })
        }
        NotchPage.BATTERY -> if (first) Mark("bolt", g.good, 18.dp) else Small("${state.power.percent}%")
        else -> {}
    }
}

/** Writing on the pill keeps its size whatever the phone's letter size is, for the pill cannot grow with it. */
@Composable
private fun Small(text: String, color: Color = LocalGlass.current.text) = Text(
    text,
    // Set by the figures themselves: an Arabic letter beside them would push the line up.
    Modifier.layout { m, c -> val p = m.measure(c); layout(p.width, 14.dp.roundToPx()) { p.place(0, (12.dp.toPx() - p[FirstBaseline]).roundToInt()) } },
    color = color, fontSize = with(LocalDensity.current) { 14.dp.toSp() }, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
)

/** Four bars that breathe while music plays. A few pictures a second are enough for it, so the phone may rest between them. */
@Composable
fun Bars(color: Color, size: Dp = 18.dp, playing: Boolean = true) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) { while (playing) { withFrameNanos { }; time += 0.045f; delay(38) } }
    Spacer(Modifier.size(size).graphicsLayer().drawWithContent {
        val w = this.size.width / 7.5f
        for (k in 0..3) {
            val a = sin(time * (3.1f + k * 0.7f) + k * 1.9f)
            val h = this.size.height * (0.55f + 0.33f * a)
            drawRoundRect(color, Offset(k * 2.1f * w + w * 0.1f, center.y - h / 2), Size(w, h), CornerRadius(w / 2))
        }
    })
}

// ---------- Greeting ----------

/** Two lines and the room around them, more of it where the phone's letters are large. */
fun Density.greeting() = maxOf(68.dp, (18.sp.toDp() + 16.sp.toDp()) * 1.42f + 20.dp)

private fun colourOf(e: NotchEvent, s: Skin) = when (e) {
    is NotchEvent.Charging -> s.g.good
    is NotchEvent.BatteryLow -> s.g.bad
    is NotchEvent.PrayerSoon, is NotchEvent.Dhikr -> if (s.g.dark) Color(0xFFE3C27A) else Color(0xFFB08430)
    is NotchEvent.Water -> Color(0xFF3FA9F0)
    else -> s.fine
}

/** What a greeting says: two lines, and what stands large at their end. */
private fun words(store: Store, e: NotchEvent?): Triple<String, String, String> = when (e) {
    null -> Triple(store.tr("المسني تحت الكاميرا،", "Touch me below the camera,"), store.tr("أو اسحبني لتحت", "or pull me down"), "")
    is NotchEvent.Charging -> Triple(store.tr("عم يشحن", "Charging"), full(store, e.power), "${e.power.percent}%")
    is NotchEvent.BatteryLow -> Triple(store.tr("البطارية ضعيفة", "Battery low"), store.tr("حطّه عالشاحن", "Time to charge"), "${e.percent}%")
    is NotchEvent.NewNote -> Triple(e.note.title.ifBlank { e.note.app }, e.note.text.ifBlank { e.note.app }, "")
    is NotchEvent.NewSong -> Triple(e.song.title, e.song.artist, "")
    is NotchEvent.PrayerSoon -> Triple(store.name(e.next.prayer, e.next.at.toLocalDate()), minutesText(store, e.minutes.toLong()).let { store.tr("بعد $it", "in $it") }, store.clock(e.next.at, false))
    NotchEvent.TimerDone -> Triple(store.tr("خلص الوقت", "Time is up"), store.tr("المؤقت وصل للصفر", "The timer has ended"), "")
    is NotchEvent.Dhikr -> Triple(e.text, "", "")
    is NotchEvent.Water -> Triple(store.tr("وقت كاسة ماء", "Time for some water"), store.tr("شربت ${e.drunk} من ${e.goal}", "${e.drunk} of ${e.goal} so far"), "")
    is NotchEvent.Remind -> Triple(e.text.ifBlank { store.tr("تذكير", "Reminder") }, store.tr("تذكير", "Reminder").takeIf { e.text.isNotBlank() && e.text.length < 30 } ?: "", "")
    is NotchEvent.Headset -> Triple(if (e.on) store.tr("السماعة اتصلت", "Earphones connected") else store.tr("السماعة انفصلت", "Earphones gone"), e.name, "")
}

/** One or two short lines about what just happened. With [onStop] it is a ringing timer. */
@Composable
private fun Greeting(store: Store, e: NotchEvent?, onStop: (() -> Unit)?) {
    val g = LocalGlass.current
    val (title, sub, end) = words(store, e)
    // Beside very large letters there is no place for the number; it goes into the line.
    val large = LocalDensity.current.fontScale > 1.4f
    Row(Modifier.fillMaxSize().padding(start = 12.dp, end = if (onStop != null) 12.dp else 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clearAndSetSemantics { }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            when (e) {
                is NotchEvent.NewNote -> AppIcon(e.note, 44.dp)
                is NotchEvent.NewSong -> Cover(e.song.cover, 44.dp, 12.dp)
                is NotchEvent.PrayerSoon -> Badge(e.next.prayer.name, g.gold)
                NotchEvent.TimerDone -> Badge("timer", g.accentText)
                null -> Badge("touch", g.accentText)
                is NotchEvent.Dhikr -> Badge("beads", g.gold)
                is NotchEvent.Water -> Badge("water", colourOf(e, LocalSkin.current))
                is NotchEvent.Remind -> Badge("alarm", g.accentText)
                is NotchEvent.Headset -> Badge("headset", g.accentText)
                else -> Badge("bolt", colourOf(e, LocalSkin.current))
            }
            Column(Modifier.weight(1f)) {
                Cut(if (large && end.isNotEmpty()) "$title $end" else title, 18, lines = if (sub.isEmpty()) 2 else 1, weight = FontWeight.Bold)
                if (sub.isNotEmpty()) Cut(sub, 16, color = g.soft)
            }
            if (end.isNotEmpty() && !large) Text(end, fontSize = 24.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        if (onStop != null) Key(store.tr("وقّف", "Stop"), true, onClick = onStop)
    }
}

// ---------- Open ----------

/** The pages in the body. The glass follows the height of the page in sight, also half way between two. */
@Composable
private fun OpenCard(
    store: Store, state: NotchState, pages: List<NotchPage>, start: Int, form: Form, open: Boolean, hole: Hole, shoulder: Float, across: Offset, most: Int, learning: Boolean,
    actions: NotchActions, onClose: () -> Unit, onTall: (Float) -> Unit, modifier: Modifier,
) = with(LocalDensity.current) {
    val pager = rememberPagerState(start) { pages.size }
    val heights = remember { mutableStateMapOf<NotchPage, Int>() }
    val top = hole.y + shoulder
    var lesson by remember { mutableIntStateOf(0) }
    val foot = MARKS.toPx() + 6.dp.toPx() + if (learning) lesson else 0
    val room = (most - top - HEAD.toPx() - foot - 8.dp.toPx()).coerceAtLeast(120.dp.toPx())
    fun tall(): Float {
        val here = pager.currentPage.coerceIn(pages.indices)
        val part = pager.currentPageOffsetFraction
        val a = heights[pages[here]] ?: 210.dp.roundToPx()
        val b = pages.getOrNull(here + if (part < 0) -1 else 1)?.let { heights[it] } ?: a
        return a + (b - a) * abs(part)
    }
    fun goal(h: Float) = shoulder + HEAD.toPx() + h + foot
    LaunchedEffect(open, pages, foot) {
        if (open) snapshotFlow { goal(tall()) to pager.isScrollInProgress }.collectLatest { (to, moving) ->
            // On the way from page to page the window has room for any of them; at rest it ends with the card.
            if (moving) { onTall(most.toFloat()); form.down.snapTo(to) }
            else { onTall(maxOf(form.down.value, to)); form.down.animateTo(to, spring(0.80f, 300f)); onTall(to) }
        }
    }
    // The neighbours can wait until the glass has come to rest.
    var rest by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (open) { delay(500); rest = true } }
    val scope = rememberCoroutineScope()
    // What is written next belongs to the page in sight, not to the one before.
    val focus = LocalFocusManager.current
    LaunchedEffect(pager.currentPage) { focus.clearFocus() }
    // Whoever hears it ring wants the button that stops it.
    LaunchedEffect(state.ringing) { val timer = pages.indexOf(NotchPage.TIMER); if (state.ringing && timer >= 0 && pager.currentPage != timer) pager.animateScrollToPage(timer) }
    val shut by rememberUpdatedState(onClose)
    Box(modifier.absoluteOffset { IntOffset((hole.x + across.x).toInt(), top.toInt()) }.size((across.y - across.x).toDp(), (HEAD.toPx() + room + foot).toDp())
        // Pushed up it closes, like the phone's own shade.
        .pointerInput(Unit) {
            var way = 0f
            detectVerticalDragGestures({ way = 0f }, { if (way < -28.dp.toPx()) shut() }) { change, by -> change.consume(); way += by }
        }) {
        // A touch between the buttons is no touch beside the card.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { at -> if (at.y > hole.y + form.down.value - top) shut() } })
        HorizontalPager(
            pager, Modifier.padding(top = HEAD).fillMaxWidth().height(room.toDp()),
            beyondViewportPageCount = if (rest) 1 else 0,
            // A short push is enough; half the width is a long way for a thumb.
            flingBehavior = PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.2f), verticalAlignment = Alignment.Top, key = { pages[it] },
        ) { i ->
            val page = pages[i]
            Box(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top).onSizeChanged { heights[page] = it.height }.padding(horizontal = 18.dp).padding(top = if (page == NotchPage.NOTES) 0.dp else HEAD)) {
                when (page) {
                    NotchPage.MUSIC -> MusicPage(store, state.song, actions, onClose)
                    NotchPage.TIMER -> TimerPage(store, state.timer, state.ringing, actions)
                    NotchPage.PRAYER -> PrayerPage(store, state.prayer) { actions.openApp(it); onClose() }
                    NotchPage.BATTERY -> BatteryPage(store, state.power)
                    NotchPage.DHIKR -> DhikrPage(store) { actions.openApp(it); onClose() }
                    NotchPage.TASKS -> TasksPage(store, minOf(room.toDp() - 60.dp, 316.dp))
                    NotchPage.WATER -> WaterPage(store)
                    NotchPage.REMIND -> RemindPage(store, minOf(room.toDp() - 60.dp, 316.dp))
                    NotchPage.CALENDAR -> CalendarPage(store)
                    NotchPage.WEATHER -> WeatherPage(store) { actions.openApp(it); onClose() }
                    NotchPage.CONTROL -> ControlPage(store, onClose)
                    NotchPage.SHELF -> ShelfPage(store, minOf(room.toDp() - 60.dp, 316.dp), onClose)
                    NotchPage.NOTES -> NotesPage(store, state.notes, actions, onClose, minOf(room.toDp() - 60.dp, 316.dp))
                }
            }
        }
        Column(Modifier.graphicsLayer {
            translationY = hole.y + form.down.value - top - foot
            // They come once the glass is nearly there, or they would run over the page on their way.
            alpha = 1f - (abs(goal(tall()) - form.down.value) / 40.dp.toPx()).coerceIn(0f, 1f)
        }) {
            if (pages.size > 1) PageMarks(store, pages, { pager.currentPage + pager.currentPageOffsetFraction }) { scope.launch { pager.animateScrollToPage(it, animationSpec = spring(0.9f, 300f)) } }
            if (learning) Text(
                store.tr("اسحب يمين وشمال للصفحات، ولفوق لتسكّر", "Swipe sideways for the pages, up to close"),
                Modifier.fillMaxWidth().onSizeChanged { lesson = it.height }.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp),
                color = LocalGlass.current.soft, fontSize = 16.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

/** Thins out where there is more to either side. */
private fun Modifier.sides(slide: ScrollState, english: Boolean) = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent()
    val w = 34.dp.toPx()
    val (first, last) = (slide.value > 0) to (slide.value < slide.maxValue)
    if (if (english) first else last) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, w), size = Size(w, size.height), blendMode = BlendMode.DstIn)
    if (if (english) last else first) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width), Offset(size.width - w, 0f), Size(w, size.height), blendMode = BlendMode.DstIn)
}

/** A symbol for each page, to go straight to it. [at] is the page in sight, also between two; a soft round ground follows it. */
@Composable
fun PageMarks(store: Store, pages: List<NotchPage>, at: () -> Float, onPick: ((Int) -> Unit)?) {
    val skin = LocalSkin.current
    val rest = skin.g.text.copy(alpha = if (skin.g.dark) 0.62f else 0.66f)
    // More of them than fit are pushed along, with the page in sight in the middle.
    val slide = rememberScrollState()
    var across by remember { mutableIntStateOf(0) }
    val mark = with(LocalDensity.current) { MARKS.toPx() }
    LaunchedEffect(pages.size, across) { snapshotFlow(at).collectLatest { slide.scrollTo((mark * (it + 0.5f) - across / 2f).roundToInt().coerceAtLeast(0)) } }
    val more = across > 0 && mark * pages.size > across
    Row(Modifier.fillMaxWidth().height(MARKS).onSizeChanged { across = it.width }.then(if (more) Modifier.sides(slide, store.english).horizontalScroll(slide) else Modifier), Arrangement.Center) {
        Row(Modifier.drawBehind {
            val x = MARKS.toPx() * (at().coerceIn(0f, pages.lastIndex.toFloat()) + 0.5f)
            drawCircle(skin.fine.copy(alpha = 0.20f), 19.dp.toPx(), Offset(if (store.english) x else size.width - x, center.y))
        }) {
            pages.forEachIndexed { i, page ->
                val name = store.tr(page.ar, page.en)
                Box(Modifier.size(MARKS).clip(CircleShape).then(if (onPick == null) Modifier else Modifier.clickable { onPick(i) }.semantics { contentDescription = name; role = Role.Tab; selected = at().roundToInt() == i }), Alignment.Center) {
                    Canvas(Modifier.size(22.dp)) { mark(page.mark, lerp(rest, skin.g.accentText, (1f - abs(i - at())).coerceIn(0f, 1f))) }
                }
            }
        }
    }
}
