package com.flix.deskmobile.notch

import android.content.Context
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.view.DisplayCutout
import android.view.WindowInsets
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class Edge { TOP, LEFT, RIGHT, BOTTOM }

/** A rectangle in plain numbers, so the sums below can be checked without a phone. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    /** Inside [o], give or take the pixel or two that rounding costs. */
    fun within(o: Box) = left >= o.left - 2 && right <= o.right + 2 && top >= o.top - 2 && bottom <= o.bottom + 2
}

/** [real] is false when the screen has no camera hole and the middle of the status bar stands in for it. */
data class Place(val hole: Hole, val edge: Edge, val real: Boolean, val width: Int, val height: Int, val bar: Int) {
    companion object {
        /** Measures the screen as it is right now: this rotation, this resolution. [c] must be a window context. */
        fun of(c: Context): Place {
            val metrics = c.getSystemService(WindowManager::class.java).maximumWindowMetrics
            val bar = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            val b = metrics.bounds
            val cutout = c.display.cutout
            return place(cutout?.boundingRects.orEmpty().map { Box(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) },
                cutout?.let(::outlines).orEmpty(), b.width(), b.height(), bar)
        }
    }
}

/** Where the person has put it: the phone's own hole moved by that much, but never off the screen. */
fun Place.moved(store: com.flix.deskmobile.Store, density: Float) = copy(hole = moved(hole, store.int("notch_dx", 0) * density, store.int("notch_dy", 0) * density, density, width, height))

/** The bounds of each closed line in the cutout's drawing. */
private fun outlines(cutout: DisplayCutout): List<Box> {
    val measure = PathMeasure(cutout.cutoutPath ?: return emptyList(), true)
    val found = mutableListOf<Box>()
    do {
        val one = Path()
        if (measure.length > 0 && measure.getSegment(0f, measure.length, one, true)) {
            val r = RectF()
            @Suppress("DEPRECATION") one.computeBounds(r, true)
            found += Box(r.left, r.top, r.right, r.bottom)
        }
    } while (measure.nextContour())
    return found
}

// From here on plain sums; app/src/test/.../PlaceCheck.kt runs them.

/**
 * [rects] are the system's rectangles around the cutouts, [drawn] the outlines from the drawing. The drawing is truer,
 * because a rectangle mostly runs on to the screen's edge, but only where it lies inside one of the rectangles: a Galaxy
 * set to a lower resolution still hands out the drawing in the pixels of the full one, a third too large and too low.
 */
fun place(rects: List<Box>, drawn: List<Box>, width: Int, height: Int, bar: Int): Place {
    val holes = rects.filter { it.width > 0 && it.height > 0 }.map { r ->
        circle(drawn.filter { it.within(r) && it.width > 4 && it.height > 4 }.maxByOrNull { it.width * it.height } ?: r, width, height)
    }
    // Of several, the one at the top and nearest the middle: that is where the status bar leaves room.
    val hole = holes.minByOrNull { (if (edge(it, width, height) == Edge.TOP) 0 else width + height) + abs(it.x - width / 2f) }
        ?: return Place(Hole(width / 2f, bar / 2f, bar / 5f), Edge.TOP, false, width, height, bar)
    return Place(hole, edge(hole, width, height), true, width, height, bar)
}

/** The circle in [b]: in its middle, or, where the box runs on to the screen's edge, at the end away from that edge. */
fun circle(b: Box, width: Int, height: Int): Hole {
    val r = minOf(b.width, b.height) / 2
    val tall = b.height > b.width
    val x = when { tall || b.left > 0 && b.right < width -> (b.left + b.right) / 2; b.left <= 0 -> b.right - r; else -> b.left + r }
    val y = when { !tall || b.top > 0 && b.bottom < height -> (b.top + b.bottom) / 2; b.top <= 0 -> b.bottom - r; else -> b.top + r }
    return Hole(x, y, r)
}

/** The edge nearest the hole; in a corner the upper one. */
fun edge(h: Hole, width: Int, height: Int) =
    listOf(Edge.TOP to h.y, Edge.LEFT to h.x, Edge.RIGHT to width - h.x, Edge.BOTTOM to height - h.y).minBy { it.second }.first

/** [h] moved. Beside it stays room for what the closed shape shows. */
fun moved(h: Hole, dx: Float, dy: Float, density: Float, width: Int, height: Int): Hole {
    if (dx == 0f && dy == 0f) return h
    val r = h.radius
    val side = minOf(r + 26 * density, width / 2f)
    return Hole((h.x + dx).coerceIn(side, width - side), (h.y + dy).coerceIn(r + 2 * density, maxOf(r + 2 * density, height * 0.4f)), r)
}

/** How wide a window over [left] to [right] is: as far to one side of the hole as to the other, so its place follows from its width alone. */
fun span(hole: Float, left: Float, right: Float, width: Int): Int = minOf(width, 2 * ceil(maxOf(hole - left, right - hole)).toInt())

/** Where a window [size] wide starts: its middle on the hole, but inside the screen. */
fun start(hole: Float, size: Int, width: Int): Int = (hole - size / 2f).roundToInt().coerceIn(0, maxOf(0, width - size))

/**
 * How far down the closed window reaches. The status bar takes every touch in its strip, also on the pill, so the window
 * goes [lip] below the strip even if the pill itself ends sooner.
 */
fun closedHeight(bottom: Int, bar: Int, lip: Int): Int = maxOf(bottom, bar + lip)
