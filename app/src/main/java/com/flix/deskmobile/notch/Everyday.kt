package com.flix.deskmobile.notch

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.Alerts
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class Task(val id: Long, val text: String, val done: Boolean)

/** [every] is in minutes, 0 for once. */
data class Reminder(val id: Long, val text: String, val at: Long, val every: Int)

/** What the counter counts, in the app and in Notchi. */
val TASBIH = listOf("سبحان الله", "الحمد لله", "الله أكبر", "لا إله إلا الله", "أستغفر الله", "اللهم صلِّ على محمد")

/** What comes up in Notchi now and then, as in the Windows program. */
val DHIKR = linkedMapOf(
    "forgive" to listOf("أستغفر الله", "أستغفر الله وأتوب إليه", "رب اغفر لي وتب عليّ إنك أنت التواب الرحيم", "أستغفر الله الذي لا إله إلا هو الحي القيوم وأتوب إليه"),
    "praise" to listOf("سبحان الله وبحمده", "سبحان الله العظيم", "سبحان الله وبحمده، سبحان الله العظيم", "الحمد لله", "لا إله إلا الله", "الله أكبر", "سبحان الله والحمد لله ولا إله إلا الله والله أكبر", "لا حول ولا قوة إلا بالله", "حسبنا الله ونعم الوكيل"),
    "salat" to listOf("اللهم صلّ وسلّم على نبينا محمد", "اللهم صلّ على محمد وعلى آل محمد"),
)

/**
 * The small things of a day: tasks, water, reminders and kept texts. All of it lies in the settings of the phone, and one
 * alarm rings for whatever is next, so it works with Notchi off and the app closed.
 */
object Everyday {
    private const val CODE = 210
    private const val MINUTE = 60_000L

    private fun <T> read(s: Store, key: String, make: (JSONObject) -> T): List<T> = runCatching {
        val a = JSONArray(s.string(key, "[]"))
        List(a.length()) { make(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun write(s: Store, key: String, all: List<JSONObject>) = s.set(key, JSONArray(all).toString())

    // Tasks.

    fun tasks(s: Store) = read(s, "tasks") { Task(it.getLong("id"), it.getString("text"), it.getBoolean("done")) }
    private fun keep(s: Store, all: List<Task>) = write(s, "tasks", all.map { JSONObject().put("id", it.id).put("text", it.text).put("done", it.done) })
    /** Before the ones that are done. */
    fun addTask(s: Store, text: String) { val (done, open) = tasks(s).partition { it.done }; keep(s, open + Task(System.currentTimeMillis(), text.trim(), false) + done) }
    fun tick(s: Store, id: Long) = keep(s, tasks(s).map { if (it.id == id) it.copy(done = !it.done) else it })
    fun removeTask(s: Store, id: Long) = keep(s, tasks(s).filter { it.id != id })
    fun clearDone(s: Store) = keep(s, tasks(s).filter { !it.done })

    // Water, in millilitres.

    fun goal(s: Store) = s.int("water_goal", 2000)
    fun glass(s: Store) = s.int("water_glass", 250)
    fun drunk(s: Store) = if (s.string("water_day", "") == LocalDate.now().toString()) s.int("water_ml", 0) else 0
    fun drink(s: Store, ml: Int) {
        s.prefs.edit().putString("water_day", LocalDate.now().toString()).putInt("water_ml", (drunk(s) + ml).coerceIn(0, 20_000)).putLong("water_at", System.currentTimeMillis()).apply()
        schedule(s.context)
    }

    /** When to say it next: some time after the last glass, but only between the two hours, and not once the goal is reached. */
    private fun thirst(s: Store): Long? {
        val every = s.int("water_every", 0)
        if (every == 0 || !NotchPage.WATER.on(s)) return null
        val (from, to) = s.int("water_from", 9) to s.int("water_to", 21)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()
        val last = s.prefs.getLong("water_at", 0).coerceAtMost(System.currentTimeMillis())
        val next = maxOf(java.time.Instant.ofEpochMilli(last + every * MINUTE).atZone(zone).toLocalDateTime(), now.plusSeconds(20))
        val day = next.toLocalDate()
        val at = when {
            drunk(s) >= goal(s) || next.hour >= to -> day.plusDays(if (day == now.toLocalDate()) 1 else 0).atTime(from, 0)
            next.hour < from -> day.atTime(from, 0)
            else -> next
        }
        return at.atZone(zone).toInstant().toEpochMilli()
    }

    // Reminders.

    fun reminders(s: Store) = read(s, "reminders") { Reminder(it.getLong("id"), it.getString("text"), it.getLong("at"), it.getInt("every")) }.sortedBy { it.at }
    private fun store(s: Store, all: List<Reminder>) { write(s, "reminders", all.map { JSONObject().put("id", it.id).put("text", it.text).put("at", it.at).put("every", it.every) }); schedule(s.context) }
    fun remind(s: Store, text: String, at: Long, every: Int = 0) = store(s, reminders(s) + Reminder(System.currentTimeMillis(), text.trim(), at, every))
    fun forget(s: Store, id: Long) = store(s, reminders(s).filter { it.id != id })

    // Kept texts, the newest first.

    fun shelf(s: Store) = runCatching { JSONArray(s.string("shelf", "[]")).let { a -> List(a.length()) { a.getString(it) } } }.getOrDefault(emptyList())
    fun put(s: Store, text: String) = s.set("shelf", JSONArray((listOf(text) + shelf(s).filter { it != text }).take(20)).toString())
    fun take(s: Store, text: String) = s.set("shelf", JSONArray(shelf(s).filter { it != text }).toString())

    // Adhkar that come up now and then.

    private var said = ""
    fun dhikr(s: Store): String? {
        val kinds = s.string("notch_dhikr_kinds", DHIKR.keys.joinToString(",")).split(',')
        val all = DHIKR.filterKeys { it in kinds }.values.flatten() + s.string("notch_dhikr_own", "").lines().map { it.trim() }.filter { it.isNotEmpty() }
        return (all.filter { it != said }.ifEmpty { all }).randomOrNull()?.also { said = it }
    }

    // The alarm.

    private fun pending(c: Context) = PendingIntent.getBroadcast(c, CODE, Intent(c, EverydayAlarm::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Sets the alarm for whatever comes first. Called with every change, and after a restart or a change of the clock. */
    fun schedule(c: Context) {
        val s = Store(c)
        val am = c.getSystemService(AlarmManager::class.java)
        val reminder = reminders(s).firstOrNull()?.at
        val water = thirst(s)
        val at = listOfNotNull(reminder, water).minOrNull() ?: return am.cancel(pending(c))
        // Nobody minds a glass of water some minutes later, and it spares the battery.
        if (at == reminder && am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c))
    }

    fun fire(c: Context) {
        val s = Store(c)
        val now = System.currentTimeMillis()
        val (due, later) = reminders(s).partition { it.at <= now + 500 }
        for (r in due) {
            // One that was missed for days is said once and not for each of them.
            NotchFeeds.live?.tell(NotchEvent.Remind(r.text))
            notify(c, s, 220 + (r.id % 50).toInt(), r.text.ifBlank { s.tr("تذكير", "Reminder") }, s.tr("تذكير من نوتشي", "A reminder from Notchi"))
        }
        val dry = thirst(s).let { it != null && it <= now + 25_000 && s.prefs.getLong("water_at", 0) + s.int("water_every", 0) * MINUTE <= now + 500 && LocalDateTime.now().hour in s.int("water_from", 9) until s.int("water_to", 21) }
        // A reminder that is due now comes first; the water is said a little later.
        if (dry && due.isEmpty()) {
            s.prefs.edit().putLong("water_at", now).apply()
            // In Notchi it is enough to see it; a sound is only for a phone nobody is looking at.
            if (NotchFeeds.live?.tell(NotchEvent.Water(drunk(s), goal(s))) != true) notify(c, s, 219, s.tr("حان وقت كأس الماء", "Time for a glass of water"), s.tr("شربت ${drunk(s)} من ${goal(s)} مل", "${drunk(s)} of ${goal(s)} ml so far"))
        }
        if (due.isEmpty()) schedule(c) else store(s, later + due.filter { it.every > 0 }.map { r -> val step = r.every * MINUTE; r.copy(at = r.at + ((now - r.at).coerceAtLeast(0) / step + 1) * step) })
    }

    private fun notify(c: Context, s: Store, id: Int, title: String, text: String) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("remind", s.tr("التذكيرات والماء", "Reminders and water"), NotificationManager.IMPORTANCE_DEFAULT))
        Alerts.show(c, id, Alerts.builder(c, "remind", title, text, "notch").setCategory(Notification.CATEGORY_REMINDER).build())
    }
}

class EverydayAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Everyday.fire(context)
}
