package com.flix.deskmobile.friend

import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.flix.deskmobile.R
import com.flix.deskmobile.Saying
import com.flix.deskmobile.Sayings
import com.flix.deskmobile.Store
import java.util.Locale

/** The sheet is 240 of its lengths wide and 200 high, with a line every 32. */
const val SHEET = 240f
private const val PITCH = 32f
private const val FIRST = -48f
private const val WIDE = 208f
/** The line with who said it. */
private const val LAST = 4
/** When it has written everything, in seconds. */
private const val WRITTEN = 6.3f

val FRIEND_KINDS = "VERSE,HADITH,PRAYER,WISDOM,PROVERB"

/** One of those that were chosen, but none of the last ones. */
fun pick(s: Store): Saying {
    val kinds = s.string("friend_kinds", FRIEND_KINDS).split(',')
    val all = Sayings.all(s.context).filter { it.arabic != s.english }
    val pool = all.filter { it.kind in kinds }.ifEmpty { all }
    val seen = s.string("friend_seen", "").split(',').mapNotNull { it.toIntOrNull() }
    val late = seen.takeLast(pool.size * 2 / 3).toSet()
    return pool.filter { it.id !in late }.ifEmpty { pool }.random().also { s.set("friend_seen", (seen + it.id).takeLast(100).joinToString(",")) }
}

/** What is written on the sheet, laid out on its lines: in lengths of the sheet, from its middle. */
class Words(context: Context, val saying: Saying) {
    private class Line(val text: String, val row: Int, val paint: TextPaint) { val wide = paint.measureText(text) }

    private val lines: List<Line>

    /** How large it is written, in lengths of the sheet. */
    val size: Float

    init {
        fun paint(size: Float, color: Long, face: Typeface) = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = size; this.color = color.toInt(); typeface = face; textLocale = Locale.forLanguageTag(if (saying.arabic) "ar" else "en")
        }
        // This hand keeps its marks close to the letters, so a verse can be large and its lines still stay apart.
        val written = if (saying.arabic) context.resources.getFont(R.font.noto_naskh) else Typeface.create("casual", Typeface.BOLD)
        // As large as fits on four lines, and a short one not larger than a hand would write it.
        var size = if (saying.arabic) 28f else 26f
        var parts: List<String>
        while (true) {
            val ink = paint(size, 0xFF10193F, written)
            val laid = StaticLayout.Builder.obtain(saying.text, 0, saying.text.length, ink, WIDE.toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED).setIncludePad(false).build()
            parts = (0 until laid.lineCount).map { saying.text.substring(laid.getLineStart(it), laid.getLineEnd(it)).trim() }
            if (parts.size <= 4 && parts.all { ink.measureText(it) <= WIDE + 2 } && apart(parts, ink) || size <= 12f) break
            size -= 0.5f
        }
        this.size = size
        val ink = paint(size, 0xFF10193F, written)
        val from = if (parts.size <= 2) 1 else 0
        val who = "— ${saying.who}"
        val name = paint((size * 0.7f).coerceIn(13f, 19f), 0xFF7E2410, Typeface.create(Typeface.DEFAULT, Typeface.BOLD))
        name.textSize *= (158f / name.measureText(who)).coerceAtMost(1f)
        lines = parts.mapIndexed { i, t -> Line(t, from + i, ink) } + Line(who, LAST, name)
    }

    /**
     * Whether every line keeps clear of the next. The marks above a letter must not come near the one over it, where a
     * fatha would be read as a kasra.
     */
    private fun apart(parts: List<String>, ink: TextPaint): Boolean {
        val (w, h, base) = Triple(SHEET.toInt(), 100, 60)
        val dots = IntArray(w * h)
        // For each column the lowest or the highest place with ink, in lengths from the line it stands on.
        fun edge(text: String, low: Boolean): IntArray {
            val picture = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            Canvas(picture).drawText(text, (w - ink.measureText(text)) / 2, base.toFloat(), ink)
            picture.getPixels(dots, 0, w, 0, 0, w, h)
            picture.recycle()
            return IntArray(w) { x ->
                val rows = if (low) h - 1 downTo 0 else 0 until h
                rows.firstOrNull { dots[it * w + x] ushr 24 > 60 }?.let { it - base } ?: if (low) -999 else 999
            }
        }
        for (i in 0 until parts.size - 1) {
            val (over, under) = edge(parts[i], true) to edge(parts[i + 1], false)
            for (x in 0 until w) for (near in maxOf(0, x - 3)..minOf(w - 1, x + 3)) if (PITCH + under[near] - over[x] < 4) return false
        }
        return true
    }

    private val rows = lines.map { it.row }.toSet()

    /** Whether the pencil has anything to do on that line. */
    fun uses(row: Float) = row < 0 || row.toInt() in rows

    /** As far as it is written [t] seconds after it began: the pencil is on line [row], [at] from the middle; halves are between two lines. */
    fun draw(canvas: Canvas, t: Float = 99f, row: Float = -1f, at: Float = 0f) {
        if (row < 0 && t < WRITTEN) return
        for (l in lines) {
            if (row >= 0 && l.row > row) continue
            val y = FIRST + PITCH * l.row - 4f
            val now = row >= 0 && l.row.toFloat() == row
            val before = if (now) canvas.save() else 0
            if (now) if (saying.arabic) canvas.clipRect(at, y - 60, SHEET, y + 40) else canvas.clipRect(-SHEET, y - 60, at, y + 40)
            // A long name keeps away from the corner that curls.
            val middle = if (l.row == LAST) ((l.wide - 110) * 0.28f).coerceIn(0f, 13f) else 0f
            canvas.drawText(l.text, middle - l.wide / 2, y, l.paint)
            if (now) canvas.restoreToCount(before)
        }
    }
}
