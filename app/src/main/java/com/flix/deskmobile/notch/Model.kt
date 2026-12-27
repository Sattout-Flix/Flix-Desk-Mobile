package com.flix.deskmobile.notch

import android.graphics.Bitmap
import com.flix.deskmobile.Store
import com.flix.deskmobile.prayer.Prayer
import java.time.ZonedDateTime

/** The pages of Notchi, each with its own switch in the settings. */
enum class NotchPage(val ar: String, val en: String) {
    MUSIC("الموسيقى", "Music"), DHIKR("الأذكار", "Adhkar"), PRAYER("الصلاة القادمة", "Next prayer"), WEATHER("الطقس", "Weather"), TIMER("المؤقت", "Timer"),
    TASKS("المهام", "Tasks"), WATER("الماء", "Water"), REMIND("التذكيرات", "Reminders"), CALENDAR("التقويم", "Calendar"),
    CONTROL("التحكم", "Controls"), SHELF("الرف", "Shelf"), BATTERY("البطارية والشحن", "Battery"), NOTES("الإشعارات", "Notifications");

    fun on(store: Store) = store.bool("notch_page_$name", true)
}

/** What the resting shape shows, as "notch_closed", and what stands on its two sides when that is [FACTS]. */
const val NOTHING = 0
const val EYES = 1
const val FACTS = 2
val NOTCH_FACTS = linkedMapOf("" to ("لا شيء" to "Empty"), "date" to ("اليوم من الشهر" to "Day"), "hijri" to ("اليوم الهجري" to "Hijri day"), "prayer" to ("الصلاة القادمة" to "Next prayer"),
    "battery" to ("البطارية" to "Battery"), "weather" to ("الطقس" to "Weather"), "tasks" to ("المهام" to "Tasks"), "water" to ("الماء" to "Water"))
fun fact(store: Store, first: Boolean) = store.string(if (first) "notch_fact_a" else "notch_fact_b", if (first) "hijri" else "battery").takeIf { it in NOTCH_FACTS } ?: ""

/** Whether it needs this for the closed shape, though the page itself is off. */
fun NotchPage.shown(store: Store) = store.int("notch_closed", NOTHING) == FACTS && name.lowercase() in listOf(fact(store, true), fact(store, false))

/** [position] was true at [at] (elapsedRealtime); while playing it runs on from there. Times in milliseconds. */
data class Song(
    val title: String, val artist: String, val cover: Bitmap?, val playing: Boolean,
    val position: Long, val at: Long, val length: Long,
    val canPrevious: Boolean, val canNext: Boolean, val canSeek: Boolean, val app: String,
)

/** Runs until [endsAt] (elapsedRealtime), or stands with [left] milliseconds when paused. */
data class Countdown(val length: Long, val endsAt: Long, val left: Long?)

data class NextPrayer(val prayer: Prayer, val at: ZonedDateTime)

data class Power(val percent: Int, val charging: Boolean, val minutesToFull: Int?)

data class Note(val key: String, val app: String, val icon: Bitmap?, val title: String, val text: String, val time: Long)

data class NotchState(
    val song: Song? = null, val timer: Countdown? = null, val prayer: NextPrayer? = null,
    val power: Power = Power(100, false, null), val notes: List<Note> = emptyList(),
    /** The timer is over and still sounding; [NotchActions.stopTimer] ends it. */
    val ringing: Boolean = false,
    /** The prayer whose adhan sounds right now; [NotchActions.stopAdhan] ends it. */
    val adhan: Prayer? = null,
)

/** The prayers Notchi speaks of. */
fun notchPrayer(store: Store, p: Prayer) = p.name in store.string("notch_prayers", (Prayer.entries - Prayer.SUNRISE).joinToString(",")).split(',')

/** Something that just happened, for which the closed shape widens for a moment. */
sealed interface NotchEvent {
    data class Charging(val power: Power) : NotchEvent
    data class BatteryLow(val percent: Int) : NotchEvent
    data class NewNote(val note: Note) : NotchEvent
    data class NewSong(val song: Song) : NotchEvent
    data class PrayerSoon(val next: NextPrayer, val minutes: Int) : NotchEvent
    /** Its time has come, whether the adhan sounds or not. */
    data class PrayerNow(val prayer: Prayer, val at: ZonedDateTime) : NotchEvent
    data object TimerDone : NotchEvent
    data class Dhikr(val text: String) : NotchEvent
    data class Water(val drunk: Int, val goal: Int) : NotchEvent
    data class Remind(val text: String) : NotchEvent
    data class Headset(val name: String, val on: Boolean) : NotchEvent
}

interface NotchActions {
    fun playPause()
    fun next()
    fun previous()
    fun seek(position: Long)
    fun startTimer(length: Long)
    fun pauseTimer()
    fun resumeTimer()
    fun stopTimer()
    fun stopAdhan()
    fun openNote(key: String)
    fun dismissNote(key: String)
    /** Opens the app itself at one of its pages. */
    fun openApp(page: String)
}

/** The camera hole in pixels of the current rotation: its middle and radius. */
data class Hole(val x: Float, val y: Float, val radius: Float)
