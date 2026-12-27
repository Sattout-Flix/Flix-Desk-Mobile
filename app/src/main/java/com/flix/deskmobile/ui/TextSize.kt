package com.flix.deskmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Store
import com.flix.deskmobile.quran.Khatma
import kotlin.math.abs
import kotlin.math.roundToInt

private val SIZES = 12..60
private const val STEP = 2

/**
 * The size of the Quran's letters, from the buttons, two fingers, or the settings. Read by pages it is at first the one that makes
 * the page whole ([whole]); another one is kept until the reader comes back to that.
 */
class TextSize(private val store: Store, private val pages: Boolean) {
    /** What makes each page whole, as far as it was drawn. */
    val fitted = IntArray(Khatma.PAGES + 1) { 21 }
    /** The page that is read. */
    var page = 1
    /** While two fingers are on the screen; kept when they leave. */
    private var held by mutableIntStateOf(0)
    /** Counts the changes, so that the reader is told of each. */
    var changes by mutableIntStateOf(0)
        private set

    val whole get() = pages && held == 0 && store.bool("read_fit", true)
    val now get() = if (held > 0) held else if (whole) fitted[page] else store.int("read_size", 28)

    fun step(way: Int) = set(now + way * STEP)
    fun fit() { store.set("read_fit", true); changes++ }

    fun hold(size: Int) { held = size.coerceIn(SIZES) }
    fun release() { val size = held; if (size > 0) { set(size); held = 0 } }

    fun set(wanted: Int) {
        val size = wanted.coerceIn(SIZES)
        // Back at what fits: the page is made whole again.
        if (pages && abs(size - fitted[page]) < STEP) return fit()
        store.prefs.edit().putInt("read_size", size).apply { if (pages) putBoolean("read_fit", false) }.apply()
        changes++
    }
}

/** Two fingers make the text larger or smaller. They are taken before the page can turn or scroll. */
@Composable
fun Modifier.pinch(size: TextSize): Modifier = pointerInput(size) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var from = 0
        var zoom = 1f
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } > 1) {
                if (from == 0) from = size.now
                zoom *= event.calculateZoom()
                size.hold((from * zoom).roundToInt())
            }
            // The finger that stays longer doesn't turn the page either.
            if (from > 0) event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
        if (from > 0) size.release()
    }
}

/** Smaller and larger, side by side. */
@Composable
fun SizeButtons(store: Store, size: TextSize) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.clip(shape).background(g.text.copy(alpha = 0.07f)).border(1.dp, g.text.copy(alpha = 0.14f), shape).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun button(sign: String, said: String, way: Int) = Box(
            Modifier.width(44.dp).fillMaxHeight().clickable { size.step(way) }.clearAndSetSemantics { contentDescription = said; role = Role.Button; onClick { size.step(way); true } }, Alignment.Center) {
            Text(store.tr("أ", "A") + sign, fontSize = if (way < 0) 15.sp else 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
        button("−", store.tr("تصغير الخط", "Smaller text"), -1)
        Box(Modifier.width(1.dp).height(22.dp).background(g.text.copy(alpha = 0.16f)))
        button("+", store.tr("تكبير الخط", "Larger text"), 1)
    }
}

/** The rest of what can be chosen for reading. */
@Composable
fun LookButton(store: Store, onClick: () -> Unit) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.size(44.dp).clip(shape).background(g.text.copy(alpha = 0.07f)).border(1.dp, g.text.copy(alpha = 0.14f), shape)
        .clickable(role = Role.Button, onClick = onClick).clearAndSetSemantics { contentDescription = store.tr("الخط والشكل", "Text and look"); role = Role.Button; onClick { onClick(); true } }, Alignment.Center) {
        Glyph("settings", g.text, 22.dp)
    }
}
