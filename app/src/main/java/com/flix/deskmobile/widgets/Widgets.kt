package com.flix.deskmobile.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.drawable.Icon
import android.os.BatteryManager
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import com.flix.deskmobile.R
import com.flix.deskmobile.Sayings
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.prayer.Prayer

enum class Kind(val provider: Class<out AppWidgetProvider>, val ar: String, val en: String, val styles: List<Pair<String, String>>) {
    CLOCK(ClockWidget::class.java, "الساعة والتاريخ", "Clock", listOf("كبيرة" to "Big", "جنبًا إلى جنب" to "Side", "مع الصلاة" to "With prayer", "في الوسط" to "Centred", "روزنامة" to "Calendar", "عقارب" to "Hands")),
    NEXT(NextWidget::class.java, "الصلاة القادمة", "Next prayer", listOf("بطاقة" to "Card", "شريط" to "Strip", "حلقة" to "Ring", "عريضة" to "Wide", "قوس" to "Arc")),
    TIMES(TimesWidget::class.java, "مواقيت اليوم", "Today's times", listOf("صف" to "Row", "قائمة" to "List", "مربعات" to "Grid", "خط اليوم" to "Day line", "دائرة اليوم" to "Day circle")),
    SAYING(SayingWidget::class.java, "آية أو حديث", "Saying", listOf("في الوسط" to "Centred", "ورقة ودبوس" to "Pinned note", "صفحة مصحف" to "Book page", "خط ذهبي" to "Gold line")),
    BATTERY(BatteryWidget::class.java, "البطارية", "Battery", listOf("حلقة" to "Ring", "شريط" to "Bar", "بطارية" to "Battery", "موجة" to "Wave")),
}

const val GLASS = 0
const val FLAT = 1
const val OUTLINE = 2
const val SKY = 3
const val ORNAMENT = 4
const val FROST = 5
const val TINT = 6

/** Parts that can be left out, a bit each; what they are depends on the kind. */
val PARTS: Map<Kind, List<Pair<String, String>>> = mapOf(
    Kind.CLOCK to listOf("التاريخ الميلادي" to "Date", "التاريخ الهجري" to "Hijri date"),
    Kind.NEXT to listOf("كم بقي" to "Time left", "وقت الصلاة" to "Its time"),
    Kind.TIMES to listOf("الشروق" to "Sunrise", "كم بقي" to "Time left", "الرموز" to "Symbols"),
    Kind.SAYING to listOf("المصدر" to "Source"),
    Kind.BATTERY to listOf("الكلمة تحت الرقم" to "Word below the number"),
)

/**
 * What the person chose for one kind of widget, or for a single one of them.
 * [lang] is empty for the app's language, [ink] 0 for the colour that suits the ground, [hide] the bits of [PARTS].
 */
data class Look(val kind: Kind, val style: Int, val frame: Int, val color: Int, val alpha: Int, val lang: String = "", val round: Int = 26, val text: Int = 100, val ink: Int = 0, val hide: Int = 0) {
    fun hides(part: Int) = hide shr part and 1 == 1
}

/** Kept for all of a kind as "w_CLOCK_style", for the single widget [id] as "w_12_style", which comes first. */
private fun Store.widget(kind: Kind, id: Int, name: String, usual: Int) = "w_${id}_$name".let { if (id != 0 && prefs.contains(it)) int(it, usual) else int("w_${kind}_$name", usual) }

/** [other] looks at another frame than the chosen one, with the transparency that goes with it. */
fun look(s: Store, kind: Kind, id: Int = 0, other: Int? = null): Look {
    val frame = other ?: s.widget(kind, id, "frame", when (kind) { Kind.SAYING -> ORNAMENT; Kind.BATTERY -> GLASS; else -> SKY })
    return Look(
    kind,
    s.widget(kind, id, "style", 0).coerceIn(0, kind.styles.lastIndex),
    frame,
    s.widget(kind, id, "color", when { frame == TINT -> s.int("accent", com.flix.deskmobile.ui.ACCENT.toInt()); kind == Kind.SAYING -> 0xFF0C3A34.toInt(); else -> 0xFF0E1326.toInt() }),
    s.widget(kind, id, "alpha", when (frame) { SKY, ORNAMENT -> 100; GLASS -> 62; FROST -> 86; TINT -> 78; else -> 60 }),
    LANGS[s.widget(kind, id, "lang", 0).coerceIn(0, 2)],
    s.widget(kind, id, "round", 26).coerceIn(0, 60),
    s.widget(kind, id, "text", 100).coerceIn(60, 140),
    s.widget(kind, id, "ink", 0),
    s.widget(kind, id, "hide", 0),
    )
}

private val LANGS = listOf("", "ar", "en")

object Widgets {
    private val layouts = mapOf(
        Kind.CLOCK to listOf(R.layout.w_clock_0, R.layout.w_clock_1, R.layout.w_clock_2, R.layout.w_clock_3, R.layout.w_clock_4, R.layout.w_clock_5),
        Kind.NEXT to listOf(R.layout.w_next_0, R.layout.w_next_1, R.layout.w_next_2, R.layout.w_next_3, R.layout.w_next_4),
        Kind.TIMES to listOf(R.layout.w_times_0, R.layout.w_times_1, R.layout.w_times_2, R.layout.w_times_3, R.layout.w_times_4),
        Kind.SAYING to listOf(R.layout.w_saying_0, R.layout.w_saying_1, R.layout.w_saying_2, R.layout.w_saying_3),
        Kind.BATTERY to listOf(R.layout.w_battery_0, R.layout.w_battery_1, R.layout.w_battery_2, R.layout.w_battery_3),
    )

    /** The size in dp each style is drawn for; other sizes scale its text. */
    fun usual(kind: Kind, style: Int): Pair<Int, Int> = when (kind) {
        Kind.CLOCK -> when (style) { 1 -> 340 to 90; 2 -> 340 to 190; 4 -> 340 to 125; else -> 340 to 165 }
        Kind.NEXT -> when (style) { 1 -> 340 to 80; 3 -> 340 to 120; else -> 165 to 175 }
        Kind.TIMES -> when (style) { 1 -> 340 to 330; 2 -> 340 to 265; else -> 340 to 175 }
        Kind.SAYING -> 340 to 175
        Kind.BATTERY -> if (style == 1) 340 to 80 else 165 to 165
    }

    /** Whether there is one on the home screen at all. */
    fun any(c: Context) = runCatching {
        val manager = AppWidgetManager.getInstance(c)
        Kind.entries.any { manager.getAppWidgetIds(ComponentName(c, it.provider)).isNotEmpty() }
    }.getOrDefault(false)

    fun updateAll(c: Context) = Kind.entries.forEach { update(c, it) }

    fun ids(c: Context, kind: Kind): IntArray = runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, kind.provider)) }.getOrDefault(IntArray(0))

    /** Whether the widget [id] differs from the others of its kind. */
    fun own(s: Store, id: Int) = s.prefs.all.keys.any { it.startsWith("w_${id}_") }

    fun forget(s: Store, ids: IntArray) {
        val edit = s.prefs.edit()
        for (key in s.prefs.all.keys) if (ids.any { key.startsWith("w_${it}_") }) edit.remove(key)
        edit.apply()
    }

    /**
     * Since Android 15 the phone's list of widgets can show them as they are, in the person's own look. Android allows this
     * only now and then, so it is done when something has changed; before that the pictures in the app's resources are shown.
     */
    fun previews(c: Context) {
        if (android.os.Build.VERSION.SDK_INT < 35) return
        val s = Store(c)
        for (kind in Kind.entries) {
            val look = look(s, kind)
            val sign = "$look ${s.english} ${s.city.id} ${s.int("accent", 0)}"
            if (s.string("w_${kind}_seen", "") == sign) continue
            runCatching {
                val (w, h) = usual(kind, look.style)
                if (AppWidgetManager.getInstance(c).setWidgetPreview(ComponentName(c, kind.provider), android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, build(c, kind, w, h, look))) s.set("w_${kind}_seen", sign)
            }
        }
    }

    fun update(c: Context, kind: Kind) {
        val manager = AppWidgetManager.getInstance(c) ?: return
        // The widget service is not there before the first unlock.
        runCatching { manager.getAppWidgetIds(ComponentName(c, kind.provider)).forEach { update(c, manager, kind, it) } }
    }

    /** Every copy on the home screen can have its own size, so each is drawn for itself. */
    fun update(c: Context, manager: AppWidgetManager, kind: Kind, id: Int) {
        val o = manager.getAppWidgetOptions(id)
        val look = look(Store(c), kind, id)
        // Upright, a widget is as narrow as its smallest width and as tall as its largest height.
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: usual(kind, look.style).first
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: usual(kind, look.style).second
        manager.updateAppWidget(id, build(c, kind, w, h, look.copy(style = fitting(kind, look.style, w, h))))
    }

    /** A widget of this kind on the home screen is too small for the chosen style. */
    fun tooSmall(c: Context, kind: Kind): Boolean {
        val manager = AppWidgetManager.getInstance(c)
        return manager.getAppWidgetIds(ComponentName(c, kind.provider)).any { id ->
            val style = look(Store(c), kind, id).style
            val o = manager.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            w > 0 && h > 0 && fitting(kind, style, w, h) != style
        }
    }

    /** The chosen style, unless the widget has a shape it cannot be drawn in: a strip in a square, a list in a low one. */
    private fun fitting(kind: Kind, style: Int, w: Int, h: Int) = when (kind) {
        Kind.CLOCK -> if (h < 105 && style != 4) 1 else if (w < 100 || h < 100) 0 else style
        Kind.NEXT -> if (w < 230 && (style == 1 || style == 3)) 0 else if (h < 105) 1 else style
        Kind.TIMES -> if (h < 200 && (style == 1 || style == 2) || style == 4 && (w < 230 || h < 130)) 0 else style
        Kind.BATTERY -> if (h < 90) 1 else style
        Kind.SAYING -> style
    }

    fun build(c: Context, kind: Kind, w: Int, h: Int, look: Look = look(Store(c), kind)): RemoteViews {
        val s = Store(c, look.lang)
        val v = RemoteViews(c.packageName, layouts.getValue(kind)[look.style])
        // A note and a book page are their own background, whatever the frame.
        val note = kind == Kind.SAYING && look.style == 1
        val page = kind == Kind.SAYING && look.style == 2
        val paper = note || page
        val dark = look.frame == FROST && !paper
        val ink = when { look.ink != 0 -> look.ink; paper -> 0xFF2A2408.toInt(); dark -> 0xFF121A33.toInt(); else -> 0xFFFFFFFF.toInt() }
        val gold = when { look.ink != 0 -> look.ink; paper -> 0xFF7A5C14.toInt(); dark -> 0xFF634210.toInt(); look.frame == SKY || look.frame == ORNAMENT -> 0xFFE8CB87.toInt(); else -> 0xFFFFF3D0.toInt() }
        fun paint(color: Int, vararg ids: Int) = ids.forEach { v.setTextColor(it, color) }
        val (w0, h0) = usual(kind, look.style)
        val k = minOf(w.toFloat() / w0, h.toFloat() / h0).coerceIn(0.55f, 1.35f)
        // The person's own size of the letters, on top of what the widget's size asks for.
        val t = k * look.text / 100f
        fun size(id: Int, sp: Float) = v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * t)
        fun show(id: Int, part: Int) = v.setViewVisibility(id, if (look.hides(part)) View.GONE else View.VISIBLE)
        val art = Art(c, w, h, k, s.english, ink, gold, look.round.toFloat())
        v.setViewOutlinePreferredRadius(android.R.id.background, look.round.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        val accent = s.int("accent", com.flix.deskmobile.ui.ACCENT.toInt())

        val picture = when {
            note -> null
            page -> art.page()
            look.frame == SKY -> art.sky(s, look)
            look.frame == ORNAMENT -> art.ornament(look.color)
            look.frame == GLASS || look.frame == FROST || look.frame == TINT -> art.glass(look.frame, look.color)
            else -> null
        }
        // The home screen draws over what was there before: another ground takes the colour or the picture of the last one away.
        if (picture != null) { v.setImageViewBitmap(R.id.bg, picture); v.setInt(R.id.bg, "setColorFilter", 0) }
        else v.setImageViewResource(R.id.bg, R.drawable.w_fill)
        if (picture == null) v.setInt(R.id.bg, "setColorFilter", if (paper) 0xFFF6E7B8.toInt() else look.color or 0xFF000000.toInt())
        // The outline has no colour of its own, only a shade that keeps white writing readable.
        val outline = look.frame == OUTLINE && !paper
        if (outline) v.setInt(R.id.bg, "setColorFilter", 0xFF000000.toInt())
        v.setInt(R.id.bg, "setImageAlpha", (if (outline) look.alpha * 7 / 10 else look.alpha) * 255 / 100)
        // The lit edge of the glass keeps its strength however clear the glass is.
        val glass = look.frame == GLASS || look.frame == FROST || look.frame == TINT
        if (look.frame == OUTLINE) v.setImageViewBitmap(R.id.shine, art.outline()) else if (glass && !paper) v.setImageViewBitmap(R.id.shine, art.shine(look.frame))
        v.setViewVisibility(R.id.shine, if ((glass || look.frame == OUTLINE) && !paper) View.VISIBLE else View.INVISIBLE)
        v.setOnClickPendingIntent(android.R.id.background, Alerts.open(c, "home"))

        // Follow the app's language or the widget's own, not the phone's.
        v.setInt(android.R.id.background, "setLayoutDirection", if (s.english) View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL)

        val date = s.today()
        val (next, at) = s.next()
        fun prayerName(sp: Float) {
            val name = s.name(next, at.toLocalDate())
            v.setImageViewBitmap(R.id.name, art.word(name, sp * t))
            v.setContentDescription(R.id.name, name)
        }
        fun countdown(sp: Float) {
            size(R.id.left, sp)
            paint(ink, R.id.left, R.id.time)
            v.setChronometerCountDown(R.id.left, true)
            v.setChronometer(R.id.left, SystemClock.elapsedRealtime() + at.toInstant().toEpochMilli() - System.currentTimeMillis(), null, true)
        }
        when (kind) {
            Kind.CLOCK -> if (look.style == 5) {
                v.setString(R.id.hands, "setTimeZone", s.city.zone)
                v.setIcon(R.id.hands, "setDial", Icon.createWithBitmap(art.dial(accent)))
                v.setIcon(R.id.hands, "setHourHand", Icon.createWithBitmap(art.hand(0.27f, 7f, ink)))
                v.setIcon(R.id.hands, "setMinuteHand", Icon.createWithBitmap(art.hand(0.38f, 4.5f, accent)))
                // In a square there is room for the clock only.
                v.setViewVisibility(R.id.side, if (w < 230 || look.hide and 3 == 3) View.GONE else View.VISIBLE)
                v.setTextViewText(R.id.weekday, s.part("EEEE", date)); size(R.id.weekday, 15f)
                v.setTextViewText(R.id.day, s.part("d", date)); size(R.id.day, 40f)
                v.setTextViewText(R.id.month, s.part("MMMM", date)); size(R.id.month, 15f)
                v.setTextViewText(R.id.hijri, s.hijri(date)); size(R.id.hijri, 12f)
                for (id in intArrayOf(R.id.weekday, R.id.day, R.id.month)) show(id, 0)
                show(R.id.hijri, 1)
                paint(gold, R.id.weekday, R.id.hijri); paint(ink, R.id.day, R.id.month)
            } else {
                v.setString(R.id.clock, "setTimeZone", s.city.zone)
                // The app's own 12 or 24 hour choice, whatever the phone's.
                val format = if (s.bool("h24", true)) "HH:mm" else "h:mm"
                v.setCharSequence(R.id.clock, "setFormat12Hour", format)
                v.setCharSequence(R.id.clock, "setFormat24Hour", format)
                v.setTextViewText(R.id.hijri, s.hijri(date))
                size(R.id.clock, listOf(54f, 40f, 46f, 48f, 44f)[look.style])
                size(R.id.hijri, if (look.style == 0) 14f else 13f)
                paint(ink, R.id.clock)
                paint(gold, R.id.hijri)
                show(R.id.hijri, 1)
                if (look.style == 4) {
                    for (id in intArrayOf(R.id.weekday, R.id.day, R.id.month)) show(id, 0)
                    v.setTextViewText(R.id.weekday, s.part("EEEE", date)); size(R.id.weekday, 13f)
                    v.setTextViewText(R.id.day, s.part("d", date)); size(R.id.day, 38f)
                    v.setTextViewText(R.id.month, s.part("MMMM", date)); size(R.id.month, 13f)
                    paint(gold, R.id.weekday)
                    paint(ink, R.id.day, R.id.month)
                } else {
                    v.setTextViewText(R.id.date, s.date(date))
                    size(R.id.date, if (look.style == 0) 15f else 13f)
                    paint(ink, R.id.date)
                    show(R.id.date, 0)
                }
                // Above the mosque, not across it.
                if (look.style == 3) v.setInt(R.id.content, "setGravity", if (look.frame == SKY) Gravity.TOP or Gravity.CENTER_HORIZONTAL else Gravity.CENTER)
                if (look.style == 2) {
                    v.setTextViewText(R.id.name, "${s.name(next, at.toLocalDate())}  ${s.clock(at)}")
                    size(R.id.name, 15f)
                    paint(ink, R.id.name)
                    v.setImageViewBitmap(R.id.icon, art.icon(next.name))
                }
            }
            Kind.NEXT -> {
                v.setTextViewText(R.id.time, s.clock(at))
                show(R.id.left, 0); show(R.id.time, 1)
                if (look.style == 4) {
                    size(R.id.time, 20f)
                    prayerName(32f); countdown(13f)
                    v.setImageViewBitmap(R.id.ring, art.arc(s.waited(), accent, next.name))
                } else if (look.style == 2) {
                    size(R.id.time, 15f)
                    prayerName(30f); countdown(13f)
                    v.setImageViewBitmap(R.id.ring, art.ring((s.waited() * 100).toInt(), accent, 7f))
                } else if (look.style == 3) {
                    size(R.id.time, 26f)
                    prayerName(38f); countdown(14f)
                    v.setImageViewBitmap(R.id.icon, art.icon(next.name))
                    v.setProgressBar(R.id.bar, 100, (s.waited() * 100).toInt(), false)
                    v.setColorStateList(R.id.bar, "setProgressTintList", ColorStateList.valueOf(accent))
                } else if (look.style == 0) {
                    v.setTextViewText(R.id.label, s.tr("الصلاة القادمة", "Next prayer"))
                    paint(ink, R.id.label)
                    size(R.id.label, 12f); size(R.id.time, 19f)
                    prayerName(34f); countdown(13f)
                    v.setInt(R.id.content, "setGravity", if (look.frame == SKY) Gravity.TOP or Gravity.CENTER_HORIZONTAL else Gravity.CENTER)
                } else {
                    size(R.id.time, 24f)
                    prayerName(32f); countdown(16f)
                    v.setImageViewBitmap(R.id.icon, art.icon(next.name))
                }
            }
            Kind.TIMES -> {
                // After isha the times turn to the coming day, as in the app.
                val day = at.toLocalDate()
                val times = s.times(day)
                v.setTextViewText(R.id.label, if (day == date) s.tr("الصلاة القادمة", "Next prayer") else s.tr("غدًا", "Tomorrow"))
                v.setTextViewText(R.id.time, s.clock(at))
                val round = look.style == 4
                size(R.id.label, if (round) 11f else 12f); size(R.id.time, if (round) 14f else 20f)
                paint(ink, R.id.label)
                show(R.id.left, 1)
                val shown = Prayer.entries.filter { it != Prayer.SUNRISE || !look.hides(0) }
                if (look.style == 3) v.setImageViewBitmap(R.id.path, art.dayLine(shown.map { times[it.ordinal] }, s.now(), accent))
                if (round) v.setImageViewBitmap(R.id.ring, art.dayRing(shown.map { times[it.ordinal] }, s.now(), at, accent))
                prayerName(if (round) 24f else 30f); countdown(if (round) 11f else 13f)
                val cells = intArrayOf(R.id.cell0, R.id.cell1, R.id.cell2, R.id.cell3, R.id.cell4, R.id.cell5)
                val icons = intArrayOf(R.id.i0, R.id.i1, R.id.i2, R.id.i3, R.id.i4, R.id.i5)
                val names = intArrayOf(R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4, R.id.n5)
                val values = intArrayOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5)
                for (p in Prayer.entries) {
                    val i = p.ordinal
                    v.setTextViewText(names[i], s.name(p, day))
                    v.setTextViewText(values[i], s.clock(times[i], look.style == 1))
                    if (p == Prayer.SUNRISE) show(cells[i], 0)
                    if (look.style != 3) { v.setImageViewBitmap(icons[i], art.icon(p.name)); show(icons[i], 2) }
                    size(names[i], listOf(12f, 16f, 14f, 12f, 13f)[look.style])
                    size(values[i], listOf(15f, 17f, 18f, 15f, 14f)[look.style])
                    paint(ink, names[i], values[i])
                    // The home screen draws over what was there, so the prayer before has to be told as well.
                    v.setInt(cells[i], "setBackgroundResource", if (p == next) R.drawable.w_next else 0)
                    if (p == next) {
                        v.setColorStateList(cells[i], "setBackgroundTintList", ColorStateList.valueOf(accent and 0xFFFFFF or (0x8C shl 24)))
                    }
                }
            }
            Kind.SAYING -> {
                val saying = Sayings.current(s)
                val verse = saying.kind == "VERSE" && saying.arabic
                v.setTextViewText(R.id.who, saying.who)
                size(R.id.who, 13f)
                show(R.id.who, 0)
                v.setViewVisibility(R.id.text, if (verse) View.INVISIBLE else View.VISIBLE)
                v.setViewVisibility(R.id.verse, if (verse) View.VISIBLE else View.GONE)
                if (verse) {
                    v.setImageViewBitmap(R.id.verse, art.verse(saying.text, w - if (look.style == 3) 54 else 40, h - if (look.style == 0) 74 else 66, look.style == 3, look.text / 100f))
                    v.setContentDescription(R.id.verse, saying.text)
                } else {
                    v.setTextViewText(R.id.text, saying.text)
                    // It takes the largest letters that fit, so smaller ones need a smaller box.
                    val less = ((100 - look.text).coerceAtLeast(0) / 100f * 0.8f * c.resources.displayMetrics.density).let { Pair((it * w / 2).toInt(), (it * h / 2).toInt()) }
                    v.setViewPadding(R.id.text, less.first, less.second, less.first, less.second)
                }
                paint(ink, R.id.text)
                paint(gold, R.id.who)
                if (look.style == 0) v.setImageViewBitmap(R.id.rule, art.rule())
            }
            Kind.BATTERY -> {
                val battery = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = battery?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100) } ?: 0
                val charging = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                v.setTextViewText(R.id.value, "$level%")
                v.setTextViewText(R.id.state, if (charging) s.tr("يُشحن الآن", "Charging") else s.tr("البطارية", "Battery"))
                size(R.id.value, listOf(30f, 24f, 26f, 38f)[look.style])
                size(R.id.state, if (look.style == 1) 14f else 12f)
                show(R.id.state, 0)
                paint(ink, R.id.value)
                paint(if (look.style == 3) ink else gold, R.id.state)
                val color = if (level <= 15 && !charging) 0xFFE5484D.toInt() else accent
                when (look.style) {
                    0 -> v.setImageViewBitmap(R.id.ring, art.ring(level, color))
                    1 -> { v.setProgressBar(R.id.bar, 100, level, false); v.setColorStateList(R.id.bar, "setProgressTintList", ColorStateList.valueOf(color)) }
                    2 -> v.setImageViewBitmap(R.id.ring, art.cell(level, color))
                    else -> v.setImageViewBitmap(R.id.ring, art.wave(level, color))
                }
            }
        }
        return v
    }
}

abstract class BaseWidget(private val kind: Kind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        ids.forEach { Widgets.update(context, manager, kind, it) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        Widgets.update(context, manager, kind, id)

    /** What was chosen for that one alone goes with it. */
    override fun onDeleted(context: Context, ids: IntArray) = Widgets.forget(Store(context), ids)
}

class ClockWidget : BaseWidget(Kind.CLOCK)
class NextWidget : BaseWidget(Kind.NEXT)
class TimesWidget : BaseWidget(Kind.TIMES)
class SayingWidget : BaseWidget(Kind.SAYING)
class BatteryWidget : BaseWidget(Kind.BATTERY)

/** Where the home screen's own widget settings lead: the widgets page, at this kind. */
class WidgetSetup : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className
        val kind = Kind.entries.find { it.provider.name == provider } ?: Kind.CLOCK
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        startActivity(Intent(this, com.flix.deskmobile.MainActivity::class.java).putExtra("page", "widgets_${kind.name}_$id").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}
