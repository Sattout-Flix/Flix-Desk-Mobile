package com.flix.deskmobile.alerts

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import com.flix.deskmobile.Alert
import com.flix.deskmobile.MainActivity
import com.flix.deskmobile.R
import com.flix.deskmobile.Sayings
import com.flix.deskmobile.Store
import com.flix.deskmobile.prayer.Prayer
import com.flix.deskmobile.ui.AdhanActivity
import com.flix.deskmobile.widgets.Widgets
import java.io.File
import java.time.ZonedDateTime

private const val PRAYER = "prayer"
private const val BEFORE = "before"
private const val ADHKAR = "adhkar"
private const val SAYING = "saying"
private const val WIRD = "wird"
private const val TICK = "tick"
private const val REFRESH = "refresh"

object Alerts {
    fun channels(c: Context) {
        val s = Store(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        fun channel(id: String, name: String, importance: Int, quiet: Boolean) =
            nm.createNotificationChannel(NotificationChannel(id, name, importance).apply {
                if (quiet) { setSound(null, null); enableVibration(false) }
            })
        channel("adhan", s.tr("الأذان", "Adhan"), NotificationManager.IMPORTANCE_HIGH, true)
        channel(PRAYER, s.tr("إشعار الصلاة", "Prayer notice"), NotificationManager.IMPORTANCE_HIGH, false)
        channel(BEFORE, s.tr("تذكير قبل الصلاة", "Before prayer"), NotificationManager.IMPORTANCE_DEFAULT, true)
        channel(ADHKAR, s.tr("الأذكار والورد", "Adhkar and wird"), NotificationManager.IMPORTANCE_DEFAULT, false)
        channel(SAYING, s.tr("آيات وأحاديث", "Sayings"), NotificationManager.IMPORTANCE_LOW, false)
        channel("update", s.tr("تحديثات التطبيق", "Updates of the app"), NotificationManager.IMPORTANCE_DEFAULT, true)
    }

    fun open(c: Context, page: String): PendingIntent = PendingIntent.getActivity(
        c, page.hashCode(),
        Intent(c, MainActivity::class.java).putExtra("page", page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun builder(c: Context, channel: String, title: String, text: String, page: String = "home") =
        Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_notify).setContentTitle(title)
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open(c, page)).setAutoCancel(true).setColor(com.flix.deskmobile.ui.ACCENT.toInt())

    fun show(c: Context, id: Int, n: Notification) {
        if (c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            c.getSystemService(NotificationManager::class.java).notify(id, n)
        }
    }

    /** One alarm per number; what it is for travels in the extras, so cancelling by number works. */
    private fun pending(c: Context, code: Int, kind: String = "", what: String = "", at: Long = 0) =
        PendingIntent.getBroadcast(
            c, code,
            Intent(c, AlarmReceiver::class.java).putExtra("kind", kind).putExtra("what", what).putExtra("at", at),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * Sets every alarm afresh for today, tomorrow and the day after. Safe to call at any time.
     * It runs on each alarm too, so the days ahead stay filled.
     */
    @Synchronized
    fun schedule(context: Context) {
        val s = Store(context)
        val c = s.context
        channels(c)
        val am = c.getSystemService(AlarmManager::class.java)
        for (code in 0 until 100) am.cancel(pending(c, code))
        val now = s.now()
        val exact = am.canScheduleExactAlarms()

        fun set(code: Int, at: ZonedDateTime, kind: String, what: String = "", clock: Boolean = false) {
            val ms = at.toInstant().toEpochMilli()
            if (ms <= System.currentTimeMillis()) return
            val pi = pending(c, code, kind, what, ms)
            when {
                !exact -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
                clock -> am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, open(c, "home")), pi)
                else -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            }
        }

        // From yesterday: in a northern summer its isha can fall after midnight.
        for (day in -1..2) {
            val date = now.toLocalDate().plusDays(day.toLong())
            val times = s.times(date)
            val base = (day + 1) * 20
            for (p in Prayer.entries) {
                val at = times[p.ordinal]
                if (s.alert(p) != Alert.SILENT) set(base + p.ordinal, at, PRAYER, p.name, clock = s.alert(p) == Alert.ADHAN || s.alert(p) == Alert.VIBRATE)
                if (s.before > 0 && s.bool("before_on", true) && p != Prayer.SUNRISE && s.alert(p) != Alert.SILENT) {
                    set(base + 6 + p.ordinal, at.minusMinutes(s.before.toLong()), BEFORE, p.name)
                }
            }
            if (s.bool("adhkar_morning", false)) set(base + 12, times[Prayer.FAJR.ordinal].plusMinutes(20), ADHKAR, "morning")
            if (s.bool("adhkar_evening", false)) set(base + 13, times[Prayer.ASR.ordinal].plusMinutes(20), ADHKAR, "evening")
            if (s.bool("wird_on", false)) set(base + 14, date.atTime(s.int("wird_hour", 20), 0).atZone(now.zone), WIRD)
            // Right after midnight: new dates on the widgets and the next days' alarms.
            set(base + 15, date.plusDays(1).atStartOfDay(now.zone).plusMinutes(1), TICK)
        }
        if (s.bool("saying_on", false)) {
            val step = s.int("saying_every", 180).coerceAtLeast(15) * 60_000L
            // Remembered, so setting the alarms again does not push it away.
            val time = System.currentTimeMillis()
            var next = s.prefs.getLong("saying_at", 0)
            if (next <= time - step || next > time + step) next = time + step
            s.prefs.edit().putLong("saying_at", next).apply()
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(c, 90, SAYING))
        }
        // So the "next prayer" widget moves on even when this prayer is silent.
        set(91, s.next().second.plusSeconds(30), TICK)
        com.flix.deskmobile.notch.NotchService.sync(c)
        com.flix.deskmobile.notch.Everyday.schedule(c)
        com.flix.deskmobile.friend.FriendService.sync(c)
        com.flix.deskmobile.Updates.plan(s)
        refresh(c)
    }

    /** Redraws the widgets now and every quarter of an hour, without waking a sleeping phone for it. */
    fun refresh(c: Context) {
        Widgets.updateAll(c)
        if (Widgets.any(c)) c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, System.currentTimeMillis() + 15 * 60_000, pending(c, 92, REFRESH))
    }

    fun newSaying(c: Context, notify: Boolean) {
        val s = Store(c)
        val saying = Sayings.next(s)
        if (notify) show(s.context, 3, builder(s.context, SAYING, saying.who, saying.text).build())
        Widgets.updateAll(s.context)
    }

    fun fire(c: Context, kind: String, what: String, at: Long) {
        val s = Store(c)
        // An alarm held back too long (phone was off) is not worth ringing.
        val late = System.currentTimeMillis() - at > 10 * 60_000
        when (kind) {
            PRAYER -> {
                val p = Prayer.valueOf(what)
                if (late || s.alert(p) == Alert.SILENT) return
                // The clock was set back a little: this one has rung already.
                if (s.prefs.getLong("rang_$what", 0) == at) return
                s.prefs.edit().putLong("rang_$what", at).commit()
                val title = if (p == Prayer.SUNRISE) s.tr("طلعت الشمس", "Sunrise")
                else s.tr("حان وقت صلاة ", "Time for ") + s.name(p)
                val city = s.city.let { s.tr(it.ar, it.en) }
                if (!s.bool("muted", false) && (s.alert(p) == Alert.VIBRATE || s.alert(p) == Alert.ADHAN && p != Prayer.SUNRISE)) {
                    c.startForegroundService(Intent(c, AdhanService::class.java).putExtra("title", title).putExtra("city", city).putExtra("prayer", what))
                } else {
                    val channel = if (s.bool("muted", false)) BEFORE else PRAYER
                    show(c, 1, builder(c, channel, title, city).build())
                }
            }
            BEFORE -> if (!late) show(c, 2, builder(c, BEFORE,
                s.tr("باقي ${s.before} دقيقة على صلاة ", "${s.before} minutes until ") + s.name(Prayer.valueOf(what)),
                s.city.let { s.tr(it.ar, it.en) }).build())
            ADHKAR -> if (!late) show(c, 4, builder(c, ADHKAR,
                if (what == "morning") s.tr("أذكار الصباح", "Morning adhkar") else s.tr("أذكار المساء", "Evening adhkar"),
                s.tr("المس للبدء", "Tap to start"), "adhkar_$what").build())
            WIRD -> if (!late) show(c, 5, builder(c, ADHKAR, s.tr("ورد القرآن", "Quran portion"),
                s.tr("وقت ورد اليوم", "Time for today's portion"), "quran").build())
            SAYING -> {
                s.prefs.edit().putLong("saying_at", 0).apply()
                newSaying(c, notify = true)
            }
        }
    }

    /** The person's own recording: one for all prayers, and one more for each that wants its own. */
    fun adhanFile(c: Context, p: Prayer? = null) = File(Store(c).context.filesDir, if (p == null) "adhan" else "adhan_${p.name}")

    /** The recordings inside the app, by the key kept in the settings. */
    val adhans = linkedMapOf("1" to R.raw.adhan_1, "2" to R.raw.adhan_2, "3" to R.raw.adhan_3, "4" to R.raw.adhan_4)

    /** "1".."4", "file" (the person's own), "file_FAJR" (own, for one prayer) or "tone" (the phone's alarm tone). */
    fun adhanChoice(s: Store) = s.string("adhan_sound", if (adhanFile(s.context).exists()) "file" else "1")

    /** What this prayer sounds like: its own choice, or else the one for all. */
    fun adhanChoice(s: Store, p: Prayer?) = (if (p == null) "" else s.string("adhan_sound_${p.name}", "")).ifEmpty { adhanChoice(s) }

    private fun fileOf(c: Context, choice: String) = when {
        choice == "file" -> adhanFile(c)
        choice.startsWith("file_") -> adhanFile(c, Prayer.valueOf(choice.substringAfter('_')))
        else -> null
    }?.takeIf { it.exists() }

    /** Quiet steps feel even to the ear when the strength goes with the square. */
    fun strength(percent: Int) = (percent / 100f).let { it * it }

    fun adhanUri(c: Context, choice: String): Uri = when {
        fileOf(c, choice) != null -> Uri.fromFile(fileOf(c, choice))
        choice == "tone" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        else -> Uri.parse("android.resource://${c.packageName}/${adhans[choice] ?: R.raw.adhan_1}")
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getStringExtra("kind") == REFRESH) return Alerts.refresh(Store(context).context)
        Alerts.fire(context, intent.getStringExtra("kind") ?: return, intent.getStringExtra("what") ?: "", intent.getLongExtra("at", 0))
        Alerts.schedule(context)
    }
}

/** Restart, clock or time zone change, app update. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Alerts.schedule(context)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) com.flix.deskmobile.Updates.arrived(Store(context))
    }
}

/** Plays the adhan, or vibrates for it, with a stop button. */
class AdhanService : Service() {
    companion object {
        /** Watched by the adhan screen. */
        val sounding = androidx.compose.runtime.mutableStateOf(false)
    }

    private var player: MediaPlayer? = null
    private var title = ""
    private var city = ""
    private var gain = 1f
    private var awake: PowerManager.WakeLock? = null
    private val vibrator by lazy { getSystemService(VibratorManager::class.java).defaultVibrator }
    private val sensors by lazy { getSystemService(SensorManager::class.java) }

    /** Turning the phone onto its face stops the adhan. One that already lay so has to be picked up first. */
    private val flip = object : SensorEventListener {
        private var up = false
        private var since = 0L
        fun reset() { up = false; since = 0 }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        override fun onSensorChanged(e: SensorEvent) {
            val z = e.values[2]
            if (z > -5f) up = true
            if (!up || z > -8.3f) { since = 0; return }
            // Held for a moment, so a shake is not taken for it.
            if (since == 0L) since = e.timestamp else if (e.timestamp - since > 500_000_000) { Log.i("FlixAdhan", "turned over"); finish() }
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    // Music pauses for the adhan, and the adhan gives way to a call. A video starting does not stop it.
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(sound)
            .setOnAudioFocusChangeListener({ if (it < 0) handler.postDelayed({ if (audio.mode != AudioManager.MODE_NORMAL) finish() }, 700) }, handler).build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacksAndMessages(null)
        if (intent?.action == "stop") {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        Alerts.channels(this)
        val s = Store(this)
        title = intent?.getStringExtra("title") ?: s.tr("الأذان", "Adhan")
        city = intent?.getStringExtra("city") ?: ""
        val prayer = runCatching { Prayer.valueOf(intent?.getStringExtra("prayer") ?: "") }.getOrNull()
        val stop = PendingIntent.getService(this, 0, Intent(this, AdhanService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        // A test opens its screen itself; a pop-up would only cover it.
        val test = intent?.getBooleanExtra("test", false) == true
        val n = Alerts.builder(this, if (test) BEFORE else "adhan", title, city)
            .setDeleteIntent(stop)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(Notification.CATEGORY_ALARM)
            // Alone in its group: Android silences what it bundles, and a silent notice cannot open the screen.
            .setGroup("adhan")
            .addAction(Notification.Action.Builder(null, s.tr("إيقاف", "Stop"), stop).build())
            .apply {
                if (prayer != null && prayer != Prayer.SUNRISE) {
                    val screen = PendingIntent.getActivity(this@AdhanService, 77, AdhanActivity.intent(this@AdhanService, prayer), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    setContentIntent(screen)
                    if (s.bool("adhan_screen", true) && !test) setFullScreenIntent(screen, true)
                }
            }.build()
        // The "ten minutes left" notice and the last prayer's have done their work.
        getSystemService(NotificationManager::class.java).run { cancel(1); cancel(2) }
        startForeground(10, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)

        // In the middle of a call only the notice comes.
        if (audio.mode != AudioManager.MODE_NORMAL) { finish(); return START_NOT_STICKY }
        quiet()
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flix:adhan").apply { acquire(15 * 60_000) }
        if (prayer != null && s.alert(prayer) == Alert.VIBRATE) {
            val beat = VibrationEffect.createWaveform(longArrayOf(0, 800, 500, 800, 1100), 0)
            if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(beat, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") vibrator.vibrate(beat, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            sounding.value = true
            Log.i("FlixAdhan", "vibrating")
            handler.postDelayed({ finish() }, 30_000)
        } else {
            audio.requestAudioFocus(focus)
            gain = Alerts.strength(s.volume(prayer))
            val choice = Alerts.adhanChoice(s, prayer)
            sounding.value = play(choice) || play("1")
            if (!sounding.value) { finish(); return START_NOT_STICKY }
            if (choice == "tone") handler.postDelayed({ finish() }, 30_000)
        }
        if (s.bool("flip_stop", true)) {
            flip.reset()
            sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(flip, it, SensorManager.SENSOR_DELAY_UI, handler) }
        }
        return START_NOT_STICKY
    }

    /** Ends whatever is sounding, vibrating or listening. */
    private fun quiet() {
        sensors.unregisterListener(flip)
        vibrator.cancel()
        player?.release()
        player = null
        awake?.let { if (it.isHeld) it.release() }
        awake = null
    }

    private fun play(choice: String): Boolean {
        player?.release()
        val made = MediaPlayer()
        player = made
        return runCatching {
            made.setAudioAttributes(sound)
            made.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            made.setDataSource(this, Alerts.adhanUri(this, choice))
            made.setOnCompletionListener { Log.i("FlixAdhan", "finished at ${it.currentPosition}ms"); finish() }
            // A file that breaks on the way gives its place to the first recording.
            made.setOnErrorListener { _, what, extra -> Log.e("FlixAdhan", "error $what $extra"); if (choice == "1" || !play("1")) finish(); true }
            made.setVolume(gain, gain)
            made.prepare()
            made.start()
            Log.i("FlixAdhan", "playing $choice at ${(gain * 100).toInt()}%: ${made.duration}ms")
        }.onFailure { Log.e("FlixAdhan", "cannot play $choice", it) }.isSuccess
    }

    /** The sound is over: a quiet notice stays behind. A new one, or the next adhan could not open its screen. */
    private fun finish() {
        quiet()
        stopForeground(STOP_FOREGROUND_REMOVE)
        Alerts.show(this, 1, Alerts.builder(this, BEFORE, title, city).build())
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        sounding.value = false
        quiet()
        audio.abandonAudioFocusRequest(focus)
    }
}
