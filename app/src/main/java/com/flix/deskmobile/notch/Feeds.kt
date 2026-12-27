package com.flix.deskmobile.notch

import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.media.AudioDeviceCallback
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.RingtoneManager
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import android.util.Log
import com.flix.deskmobile.MainActivity
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.AdhanService
import com.flix.deskmobile.alerts.Alerts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Everything Notchi shows, from the system to [state] and [events].
 *
 * Nothing is asked for over and over: each feed hears of changes. A feed is only connected while its page is on
 * and the screen is lit; on waking up everything is read once. What comes from players and notifications stays in
 * memory and is never written down or logged.
 */
class NotchFeeds(context: Context, private val scope: CoroutineScope) : NotchActions {
    companion object {
        /** The running one: the listener and the timer's alarm report to it. */
        @Volatile internal var live: NotchFeeds? = null
            private set

        /** The prayer announced last. Outlives a new window, so no prayer is announced twice. */
        private var announced = 0L

        /** When the last dhikr came up. */
        private var recited = 0L
    }

    private val c = context.applicationContext
    private val store = Store(c)
    private val main = Handler(Looper.getMainLooper())
    private val keyguard = c.getSystemService(KeyguardManager::class.java)

    private val _state = MutableStateFlow(NotchState())
    val state: StateFlow<NotchState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<NotchEvent>(extraBufferCapacity = 32, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<NotchEvent> = _events.asSharedFlow()

    @Volatile private var running = false
    @Volatile private var awake = false
    /** When the timer rang while the screen was off; whoever picks the phone up for it still gets to see it. */
    private var rang = 0L

    // One after the other and away from the main thread: pictures are made smaller here.
    private val line = Dispatchers.Default.limitedParallelism(1)

    private fun work(f: () -> Unit) { scope.launch(line) { alone(f) } }
    private fun later(ms: Long, f: () -> Unit): Job = scope.launch(line) { delay(ms); alone(f) }
    /** The lock is for [start] and [stop], which come from other threads. */
    private fun alone(f: () -> Unit) { synchronized(this) { if (running) careful(f) } }

    /** Other apps can hand over anything, or be gone by now. Only the kind of error is logged: its text could quote them. */
    private fun <T> careful(f: () -> T): T? = try { f() } catch (e: Exception) { Log.w("FlixNotch", e.javaClass.name); null }

    // ---- Names and pictures of apps, kept in memory

    private val names = HashMap<String, String>()
    private val icons = HashMap<String, Bitmap?>()

    private fun info(app: String, info: ApplicationInfo?) = info ?: runCatching { c.packageManager.getApplicationInfo(app, 0) }.getOrNull()

    private fun name(app: String, info: ApplicationInfo? = null): String = names[app]
        ?: info(app, info)?.let { c.packageManager.getApplicationLabel(it).toString() }?.also { names[app] = it } ?: ""

    private fun icon(app: String, info: ApplicationInfo?): Bitmap? = icons.getOrPut(app) {
        info(app, info)?.let { i ->
            val picture = c.packageManager.getApplicationIcon(i)
            Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also { picture.setBounds(0, 0, 128, 128); picture.draw(Canvas(it)) }
        }
    }

    /** Only small copies are kept: a cover can be many megabytes. */
    private fun shrink(b: Bitmap, side: Int): Bitmap {
        val f = side.toFloat() / maxOf(b.width, b.height)
        return if (f >= 1) b else Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
    }

    // ---- The five feeds

    private val music = Music()
    private val timer = Timer()
    private val prayer = PrayerFeed()
    private val battery = Battery()
    private val notes = Notes()
    private val dhikr = Recital()
    private val sky = SkyFeed()
    private val feeds = listOf(music, timer, prayer, battery, notes, dhikr, sky)

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> notes.hear { notes.publish() }
                // Private ones go now, or they would flash up on the lock screen at the next waking.
                Intent.ACTION_SCREEN_OFF -> { awake = false; work { notes.publish(locked = true); refresh() } }
                Intent.ACTION_SCREEN_ON -> {
                    awake = true
                    work {
                        refresh()
                        if (rang > 0 && SystemClock.elapsedRealtime() - rang < NotchTimer.RINGING) _events.tryEmit(NotchEvent.TimerDone)
                        rang = 0
                    }
                }
            }
        }
    }

    // Kept in a field: the preferences themselves only hold it weakly.
    private val settings = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when {
            key == NotchTimer.KEY -> timer.hear { timer.show() }
            key == NotchTimer.LIVE -> work { NotchTimer.notice(c) }
            key != null && key.startsWith("notch_dhikr") -> dhikr.hear { dhikr.again() }
            key != null && key.startsWith("notch_prayer") -> prayer.hear { prayer.show() }
            // Looks only; the drawing hears of those by itself.
            key == "notch_dx" || key == "notch_dy" || key == "notch_wide" || key == "notch_tall" -> Unit
            key == null || key.startsWith("notch_") -> work { refresh() }
            key == "weather_on" || key == "city" -> { sky.hear { sky.look() }; prayer.hear { prayer.show() } }
            key.startsWith("weather") -> Unit
            else -> prayer.hear { prayer.show() }
        }
    }

    /** The person gave or took the access to notifications. */
    private val access = object : ContentObserver(main) {
        override fun onChange(self: Boolean) = work { refresh() }
    }

    @Synchronized
    fun start() {
        if (running) return
        running = true
        live = this
        c.registerReceiver(screen, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) })
        store.prefs.registerOnSharedPreferenceChangeListener(settings)
        c.contentResolver.registerContentObserver(Settings.Secure.getUriFor("enabled_notification_listeners"), false, access)
        awake = c.getSystemService(PowerManager::class.java).isInteractive
        c.getSystemService(AudioManager::class.java).registerAudioDeviceCallback(headsets, main)
        work { NotchTimer.check(c); refresh() }
    }

    @Synchronized
    fun stop() {
        if (!running) return
        running = false
        c.unregisterReceiver(screen)
        store.prefs.unregisterOnSharedPreferenceChangeListener(settings)
        c.contentResolver.unregisterContentObserver(access)
        c.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(headsets)
        headsets.first = true
        for (f in feeds) careful { f.set(false); f.forget() }
        _state.value = NotchState()
        if (live === this) { live = null; NotchListener.close() }
    }

    /** Something to say, unless the person does not want to hear of it. True when somebody may see it. */
    internal fun tell(e: NotchEvent): Boolean {
        val kind = when (e) { is NotchEvent.NewSong -> "songs"; is NotchEvent.Charging -> "charge"; is NotchEvent.NewNote -> "notes"; is NotchEvent.Headset -> "headset"; is NotchEvent.Dhikr -> "dhikr"; is NotchEvent.Water -> "water"; else -> "" }
        if (kind.isNotEmpty() && (store.bool("notch_calm", false) || !store.bool("notch_tell_$kind", true))) return false
        return awake && _events.tryEmit(e) && !keyguard.isKeyguardLocked
    }

    /** Earphones that come and go. The phone begins by naming all that are there, which is no news. */
    private val headsets = object : AudioDeviceCallback() {
        var first = true
        private val worn = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET)
        private fun say(all: Array<out AudioDeviceInfo>, on: Boolean) { all.firstOrNull { it.isSink && it.type in worn }?.let { d -> tell(NotchEvent.Headset(d.productName?.toString().orEmpty().takeIf { it != Build.MODEL } ?: "", on)) } }
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) { if (first) first = false else say(added, true) }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = say(removed, false)
    }

    /** Connects and disconnects each feed as its page, the access and the screen ask for it. */
    private fun refresh() {
        val allowed = NotchListener.allowed(c)
        for (f in feeds) careful {
            val wanted = (f.page.on(store) || f.page.shown(store)) && (allowed || f !== music && f !== notes)
            f.set(wanted && awake)
            if (!wanted) { f.forget(); _state.update { f.without(it) } }
        }
        if (!wantsNotes) NotchListener.close()
    }

    private abstract inner class Feed(val page: NotchPage) {
        private var on = false
        fun set(wanted: Boolean) {
            if (wanted == on) return
            on = wanted
            if (on) open() else close()
        }
        /** For what a feed hears: dropped when it was disconnected in the meantime. */
        fun hear(f: () -> Unit) = work { if (on) f() }
        abstract fun open()
        abstract fun close()
        /** The page is off: nothing of it stays in memory. */
        open fun forget() = Unit
        abstract fun without(s: NotchState): NotchState
    }

    // ---- Music

    private inner class Music : Feed(NotchPage.MUSIC), MediaSessionManager.OnActiveSessionsChangedListener {
        private val manager = c.getSystemService(MediaSessionManager::class.java)
        private var players = listOf<Player>()
        var current: Player? = null
            private set
        /** The player shown last, to find it again after the screen was off. */
        private var last: MediaSession.Token? = null
        private var told = ""
        private var telling: Job? = null

        override fun open() {
            manager.addOnActiveSessionsChangedListener(this, NotchListener.name(c), main)
            take(manager.getActiveSessions(NotchListener.name(c)), quiet = true)
        }

        override fun close() {
            manager.removeOnActiveSessionsChangedListener(this)
            telling?.cancel()
            players.forEach { it.close() }
            players = emptyList()
            current = null
        }

        override fun forget() { last = null; told = "" }
        override fun without(s: NotchState) = s.copy(song = null)

        override fun onActiveSessionsChanged(sessions: List<MediaController>?) = hear { take(sessions.orEmpty()) }

        private fun take(sessions: List<MediaController>, quiet: Boolean = false) {
            val old = players
            players = sessions.map { s -> old.find { it.controller.sessionToken == s.sessionToken } ?: Player(s).also { it.open() } }
            (old - players.toSet()).forEach { it.close() }
            show(quiet)
        }

        /** The one that began to play last; when all is quiet the one shown before, or the system's first. */
        fun show(quiet: Boolean = false) {
            current = players.filter { it.playing }.maxByOrNull { it.since }
                ?: players.filter { it.paused }.let { rest -> rest.find { it.controller.sessionToken == last } ?: rest.firstOrNull() }
            last = current?.controller?.sessionToken ?: last
            val song = current?.song()
            _state.update { it.copy(song = song) }

            // Greeted when a player begins, not again for each of its songs.
            val name = song?.app ?: ""
            if (name == told || !quiet && song?.playing == false) return
            told = name
            telling?.cancel()
            if (quiet || song == null) return
            // Title, state and cover come one by one; a moment later they are together.
            telling = later(400) { _state.value.song?.let { if (it.playing) tell(NotchEvent.NewSong(it)) } }
        }

        fun gone(p: Player) { p.close(); players = players - p; show() }
    }

    /** One player, read once and then kept up to date by its own calls. */
    private inner class Player(val controller: MediaController) : MediaController.Callback() {
        private val app = name(controller.packageName)
        private var title = ""
        private var artist = ""
        private var cover: Bitmap? = null
        private var length = 0L
        private var state: PlaybackState? = null
        var since = 0L
            private set
        val playing get() = state?.isActive == true
        val paused get() = state?.state == PlaybackState.STATE_PAUSED

        fun open() {
            controller.registerCallback(this, main)
            careful { read(controller.metadata) }
            read(controller.playbackState)
        }

        fun close() = controller.unregisterCallback(this)

        override fun onPlaybackStateChanged(s: PlaybackState?) = music.hear { read(s); music.show() }
        override fun onMetadataChanged(m: MediaMetadata?) = music.hear { careful { read(m) }; music.show() }
        override fun onSessionDestroyed() = music.hear { music.gone(this) }

        private fun read(s: PlaybackState?) {
            val before = playing
            state = s
            if (playing && !before) since = SystemClock.elapsedRealtime()
        }

        private fun read(m: MediaMetadata?) {
            fun text(vararg keys: String) = keys.firstNotNullOfOrNull { k -> m?.getText(k)?.toString()?.takeIf { it.isNotBlank() } } ?: ""
            title = text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            artist = text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            length = m?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0) ?: 0
            val art = listOf(MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                .firstNotNullOfOrNull { m?.getBitmap(it) }?.let { shrink(it, 256) }
            // Players repeat themselves; the same picture keeps its object, so nothing is drawn anew.
            if (art == null || cover?.sameAs(art) != true) cover = art
        }

        fun song(): Song {
            val now = SystemClock.elapsedRealtime()
            val s = state
            val at = s?.lastPositionUpdateTime ?: 0
            val speed = s?.playbackSpeed ?: 1f
            var position = s?.position?.coerceAtLeast(0) ?: 0
            // The screen runs on at normal speed. A podcast at another one is brought up to this moment here.
            val moved = playing && at > 0 && speed != 1f
            if (moved) position += ((now - at) * speed).toLong()
            if (length > 0) position = position.coerceAtMost(length)
            fun can(action: Long) = (s?.actions ?: 0) and action != 0L
            return Song(
                title.ifEmpty { app }, artist, cover, playing, position, if (moved || at <= 0) now else at, length,
                can(PlaybackState.ACTION_SKIP_TO_PREVIOUS), can(PlaybackState.ACTION_SKIP_TO_NEXT),
                can(PlaybackState.ACTION_SEEK_TO) && length > 0, app,
            )
        }
    }

    private fun play(f: MediaController.TransportControls.(Player) -> Unit) =
        music.hear { music.current?.let { it.controller.transportControls.f(it) } }

    override fun playPause() = play { if (it.playing) pause() else play() }
    override fun next() = play { skipToNext() }
    override fun previous() = play { skipToPrevious() }
    override fun seek(position: Long) = play { seekTo(position) }

    // ---- Timer

    private inner class Timer : Feed(NotchPage.TIMER) {
        override fun open() = show()
        override fun close() = Unit
        override fun without(s: NotchState) = s.copy(timer = null, ringing = false)
        fun show() { val now = NotchTimer.read(store); _state.update { it.copy(timer = now) } }
    }

    override fun startTimer(length: Long) = work { if (length > 0) NotchTimer.start(c, length) }
    override fun pauseTimer() = work { NotchTimer.pause(c) }
    override fun resumeTimer() = work { NotchTimer.resume(c) }
    /** Also ends the ringing of one that is over. */
    override fun stopTimer() = work { rang = 0; NotchTimer.stop(c) }

    /** From the alarm. */
    internal fun timerDone() = work {
        if (NotchPage.TIMER.on(store)) {
            _state.update { it.copy(ringing = true) }
            if (awake) _events.tryEmit(NotchEvent.TimerDone) else rang = SystemClock.elapsedRealtime()
        }
    }
    /** Stopped, wiped away, or silent by itself after a minute. */
    internal fun timerQuiet() = work { rang = 0; _state.update { it.copy(ringing = false) } }

    // ---- Adhkar that come up now and then

    private inner class Recital : Feed(NotchPage.DHIKR) {
        private var job: Job? = null
        override fun open() = again()
        override fun close() { job?.cancel() }
        override fun without(s: NotchState) = s

        /** The clock only runs while the screen is on; after a long sleep one comes soon, but not right with the light. */
        fun again() {
            job?.cancel()
            if (!store.bool("notch_dhikr", true)) return
            val now = SystemClock.elapsedRealtime()
            val at = if (recited == 0L) now + 12_000 else maxOf(recited + store.int("notch_dhikr_gap", 15) * 60_000L, now + 8_000)
            job = later(at - now) { recited = SystemClock.elapsedRealtime(); Everyday.dhikr(store)?.let { tell(NotchEvent.Dhikr(it)) }; again() }
        }
    }

    // ---- Next prayer

    private inner class PrayerFeed : Feed(NotchPage.PRAYER) {
        private var job: Job? = null
        private var adhan: Job? = null
        /** What is waited for, to be greeted when it comes. */
        private var due: NextPrayer? = null
        private val clock = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = hear { show() }
        }

        override fun open() {
            c.registerReceiver(clock, IntentFilter(Intent.ACTION_TIME_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED) })
            adhan = scope.launch { androidx.compose.runtime.snapshotFlow { AdhanService.playing.value }.collect { p -> _state.update { it.copy(adhan = p) } } }
            show()
        }

        override fun close() { job?.cancel(); adhan?.cancel(); due = null; c.unregisterReceiver(clock) }
        override fun without(s: NotchState) = s.copy(prayer = null, adhan = null)

        /** Sleeps until the reminder or the prayer itself, whichever comes first, and looks again. */
        fun show() {
            job?.cancel()
            val next = store.next().let { NextPrayer(it.first, it.second) }
            due?.let { d -> if (d.at != next.at && System.currentTimeMillis() - d.at.toInstant().toEpochMilli() in 0..60_000 && store.bool("notch_adhan", true) && notchPrayer(store, d.prayer)) tell(NotchEvent.PrayerNow(d.prayer, d.at)) }
            due = next
            _state.update { it.copy(prayer = next) }
            val at = next.at.toInstant().toEpochMilli()
            val left = at - System.currentTimeMillis()
            // Without a choice of its own the same as for the reminder that comes as a notification.
            val ahead = store.int("notch_prayer_ahead", -1).let { if (it >= 0) it * 60_000L else if (store.bool("before_on", true)) store.before * 60_000L else 0 }
            if (left in 1..ahead && announced != at && notchPrayer(store, next.prayer)) {
                announced = at
                tell(NotchEvent.PrayerSoon(next, ((left + 59_999) / 60_000).toInt()))
            }
            job = later((if (left > ahead) left - ahead else left).coerceAtLeast(0) + 50) { show() }
        }
    }

    // ---- Weather

    private inner class SkyFeed : Feed(NotchPage.WEATHER) {
        private var job: Job? = null
        override fun open() = look()
        override fun close() { job?.cancel() }
        override fun without(s: NotchState) = s

        /** Asks when it is time to, and sleeps until the next time. The answer comes by way of the settings. */
        fun look() {
            job?.cancel()
            if (!Forecast.on(store)) return
            Forecast.look(store)
            job = later(Forecast.wait(store).coerceAtLeast(60_000)) { look() }
        }
    }

    // ---- Battery

    private inner class Battery : Feed(NotchPage.BATTERY) {
        private val manager = c.getSystemService(BatteryManager::class.java)
        private var known: Power? = null
        private var low = false
        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = hear { read(intent) }
        }

        override fun open() { c.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { read(it) } }
        override fun close() = c.unregisterReceiver(receiver)
        override fun forget() { known = null; low = false }
        override fun without(s: NotchState) = s.copy(power = NotchState().power)

        private fun read(i: Intent) {
            val percent = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val left = if (plugged) careful { manager.computeChargeTimeRemaining() } ?: 0 else 0
            val now = Power(percent, plugged, if (left > 0) ((left + 59_999) / 60_000).toInt() else null)
            val before = known
            known = now
            _state.update { it.copy(power = now) }
            // The first reading only says how things are; it is no news.
            if (before != null && plugged && !before.charging) tell(NotchEvent.Charging(now))
            // Some batteries step up and down by one; that is not falling to 15 again.
            if (percent > 17) low = false
            if (percent <= 15 && !low) {
                low = true
                if (before != null && !plugged) tell(NotchEvent.BatteryLow(percent))
            }
        }
    }

    // ---- Notifications

    /** On the lock screen a [secret] one is never seen, a [public] one always, any other as the person chose for the phone. */
    private class Held(val note: Note, val secret: Boolean, val public: Boolean)

    private inner class Notes : Feed(NotchPage.NOTES) {
        private val held = HashMap<String, Held>()
        /** Something came or went while nobody was looking. */
        @Volatile var stale = true

        override fun open() {
            val door = NotchListener.live
            if (door == null) {
                NotchListener.connect(c)
                later(5000) { if (NotchListener.live == null && NotchListener.allowed(c)) NotchListener.reconnect(c) }
            } else if (stale) read(door) else publish()
        }

        override fun close() = Unit
        override fun forget() { held.clear(); stale = true }
        override fun without(s: NotchState) = s.copy(notes = emptyList())

        /** All that are there, without events: none of them is new. */
        fun read(door: NotchListener) {
            stale = false
            val ranks = door.currentRanking
            held.clear()
            for (n in door.activeNotifications.orEmpty()) careful { hold(n, ranks) }?.let { held[n.key] = it }
            publish()
        }

        fun posted(n: StatusBarNotification, ranks: RankingMap) {
            val h = careful { hold(n, ranks) }
            val before = held[n.key]?.note
            // Another message in the same chat comes as an update of the first; it is news all the same.
            val new = before == null || h != null && h.note.text != before.text &&
                n.notification.category == Notification.CATEGORY_MESSAGE && n.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE == 0
            if (h == null) held.remove(n.key) else held[n.key] = h
            publish()
            if (h == null || !new) return
            // While "do not disturb" holds it back it is only in the list.
            val rank = Ranking()
            if (ranks.getRanking(n.key, rank) && rank.matchesInterruptionFilter() && !popsUp(rank) && _state.value.notes.any { it.key == n.key }) {
                tell(NotchEvent.NewNote(h.note))
            }
        }

        /** The phone shows these at the top by itself; a second greeting would lie right under it. */
        private fun popsUp(rank: Ranking) = rank.importance >= NotificationManager.IMPORTANCE_HIGH &&
            careful { Settings.Global.getInt(c.contentResolver, "heads_up_notifications_enabled", 1) } != 0

        fun removed(key: String) { if (held.remove(key) != null) publish() }

        fun publish(locked: Boolean = keyguard.isKeyguardLocked) {
            val seen = if (!locked) held.values else {
                // The two switches of the system: notifications on the lock screen, and their contents too.
                val any = chosen("lock_screen_show_notifications", 1)
                val full = chosen("lock_screen_allow_private_notifications", 0)
                held.values.filter { any && !it.secret && (full || it.public) }
            }
            val list = seen.map { it.note }.sortedByDescending { it.time }.take(20)
            _state.update { it.copy(notes = list) }
        }

        /** What cannot be read counts as "no": rather too little on the lock screen than too much. */
        private fun chosen(key: String, usual: Int) = careful { Settings.Secure.getInt(c.contentResolver, key, usual) } == 1

        /** Null for those Notchi leaves out. */
        private fun hold(s: StatusBarNotification, ranks: RankingMap): Held? {
            val n = s.notification
            val x = n.extras
            if (s.packageName == c.packageName || !s.isClearable) return null
            if (n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_FOREGROUND_SERVICE) != 0) return null
            if (x.containsKey(Notification.EXTRA_MEDIA_SESSION) || n.category == Notification.CATEGORY_TRANSPORT) return null
            val rank = Ranking()
            if (!ranks.getRanking(s.key, rank) || rank.importance < NotificationManager.IMPORTANCE_DEFAULT) return null
            fun text(key: String) = x.getCharSequence(key)?.toString()?.trim()?.take(500) ?: ""
            val title = text(Notification.EXTRA_TITLE)
            val text = text(Notification.EXTRA_TEXT).ifEmpty { text(Notification.EXTRA_BIG_TEXT) }
            if (title.isEmpty() && text.isEmpty()) return null
            // The system puts it in; it opens name and icon also of apps this one may not look up.
            @Suppress("DEPRECATION") val info = x.getParcelable<ApplicationInfo>("android.appInfo")
            // What the person chose for the lock screen for this app or kind arrives here.
            val own = rank.lockscreenVisibilityOverride
            val secret = own == Notification.VISIBILITY_SECRET || own == Notification.VISIBILITY_PRIVATE || n.visibility == Notification.VISIBILITY_SECRET
            val note = Note(s.key, name(s.packageName, info), icon(s.packageName, info), title, text, s.postTime)
            return Held(note, secret, n.visibility == Notification.VISIBILITY_PUBLIC)
        }
    }

    internal val wantsNotes get() = running && NotchPage.NOTES.on(store)

    // From the listener, on the main thread. With the screen off they are only marked as there.
    internal fun connected() { notes.stale = true; notes.hear { NotchListener.live?.let { notes.read(it) } } }
    internal fun disconnected() { notes.stale = true; work { notes.forget(); _state.update { notes.without(it) }; refresh() } }
    internal fun posted(n: StatusBarNotification, ranks: RankingMap) { if (awake) notes.hear { notes.posted(n, ranks) } else notes.stale = true }
    internal fun removed(key: String) { if (awake) notes.hear { notes.removed(key) } else notes.stale = true }

    override fun openNote(key: String) = work {
        val door = NotchListener.live
        val n = door?.getActiveNotifications(arrayOf(key))?.firstOrNull()?.notification
        n?.contentIntent?.let { target ->
            val options = ActivityOptions.makeBasic()
            // Since Android 14 the sender has to say that the other app may come to the front on its behalf. The person tapped it.
            if (Build.VERSION.SDK_INT >= 36) options.pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
            else if (Build.VERSION.SDK_INT >= 34) @Suppress("DEPRECATION") {
                options.pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            target.send(c, 0, null, null, null, null, options.toBundle())
            // The notification shade does this for its own taps only.
            if (n.flags and Notification.FLAG_AUTO_CANCEL != 0) door.cancelNotification(key)
        }
    }

    override fun dismissNote(key: String) = work { NotchListener.live?.cancelNotification(key); notes.removed(key) }

    override fun stopAdhan() { c.startService(Intent(c, AdhanService::class.java).setAction("stop")) }

    override fun openApp(page: String) = work {
        c.startActivity(Intent(c, MainActivity::class.java).putExtra("page", page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }
}

/**
 * The timer is a line in the settings, one exact alarm and a notice, so it goes on and rings on time even when
 * this process is long gone.
 */
internal object NotchTimer {
    const val KEY = "notch_timer"
    /** Whether the running timer is also a notification, on new phones a Live Update. */
    const val LIVE = "notch_live"
    /** How long it rings at most. Some alarm tones never end by themselves. */
    const val RINGING = 60_000L
    // The prayer alerts use numbers up to 100, for alarms and for notifications.
    private const val RUNNING_ID = 200
    private const val DONE_ID = 201
    private const val RING = "ring"
    private const val QUIET = "quiet"
    private const val PAUSE = "pause"
    private const val RESUME = "resume"
    private const val STOP = "stop"
    private val codes = listOf(RING, QUIET, PAUSE, RESUME, STOP)

    /** Kept: length, end, what is left when paused (else -1), and which start of the phone the end belongs to. */
    fun read(s: Store): Countdown? {
        val f = s.string(KEY, "").split(' ').mapNotNull { it.toLongOrNull() }
        if (f.size != 4) return null
        val (length, end, left, boot) = f
        return when {
            left >= 0 -> Countdown(length, 0, left)
            // The clock it runs on begins anew with every start of the phone.
            boot != boots(s) -> null
            else -> Countdown(length, end, null)
        }
    }

    private fun boots(s: Store) = Settings.Global.getInt(s.context.contentResolver, Settings.Global.BOOT_COUNT, 0).toLong()

    private fun write(c: Context, t: Countdown?) {
        val s = Store(c)
        val line = if (t == null) "" else "${t.length} ${t.endsAt} ${t.left ?: -1} ${boots(s)}"
        // Written at once: the process may be ended any moment.
        s.prefs.edit().putString(KEY, line).commit()
        notice(c)
    }

    private fun pending(c: Context, what: String, at: Long = 0, length: Long = 0) = PendingIntent.getBroadcast(
        c, RUNNING_ID + codes.indexOf(what), Intent(c, NotchAlarm::class.java).setAction(what).putExtra("at", at).putExtra("length", length),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun run(c: Context, length: Long, left: Long) {
        val end = SystemClock.elapsedRealtime() + left
        write(c, Countdown(length, end, null))
        alarm(c, end)
    }

    private fun alarm(c: Context, end: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, pending(c, RING))
        else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, pending(c, RING))
    }

    private fun noAlarm(c: Context) = c.getSystemService(AlarmManager::class.java).cancel(pending(c, RING))
    private fun hush(c: Context) { c.getSystemService(NotificationManager::class.java).cancel(DONE_ID); NotchFeeds.live?.timerQuiet() }

    @Synchronized
    fun start(c: Context, length: Long) { hush(c); run(c, length, length) }

    @Synchronized
    fun pause(c: Context) {
        val t = read(Store(c)) ?: return
        if (t.left != null) return
        noAlarm(c)
        write(c, t.copy(endsAt = 0, left = (t.endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)))
    }

    @Synchronized
    fun resume(c: Context) { read(Store(c))?.let { t -> t.left?.let { run(c, t.length, it) } } }

    @Synchronized
    fun stop(c: Context) { noAlarm(c); write(c, null); hush(c) }

    /** After a start of the process: an update takes the notice away, and maybe the alarm. One that was missed rings now. */
    @Synchronized
    fun check(c: Context) {
        notice(c)
        val t = read(Store(c)) ?: return
        if (t.left != null) return
        if (t.endsAt > SystemClock.elapsedRealtime()) alarm(c, t.endsAt) else ring(c)
    }

    /** Does nothing unless a timer is really over, so it may be called twice. */
    @Synchronized
    private fun ring(c: Context) {
        val s = Store(c)
        val t = read(s) ?: return
        if (t.left != null || t.endsAt > SystemClock.elapsedRealtime() + 100) return
        write(c, null)
        // Not high: Notchi itself opens for it, and a pop-up would lie right on top.
        val channel = NotificationChannel("timer", s.tr("انتهاء المؤقت", "Timer finished"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            // As an alarm, so it is heard on a muted phone too, like the one of the clock.
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 800)
        }
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        Alerts.show(c, DONE_ID, done(c, s, channel.id, t.length).setTimeoutAfter(RINGING)
            .setDeleteIntent(pending(c, QUIET, SystemClock.elapsedRealtime(), t.length)).build())
        NotchFeeds.live?.timerDone()
    }

    /** It rang to the end and nobody came: a silent notice stays. One that was wiped away does not come back. */
    private fun quiet(c: Context, rang: Long, length: Long) {
        NotchFeeds.live?.timerQuiet()
        if (SystemClock.elapsedRealtime() - rang < RINGING) return
        Alerts.channels(c)
        Alerts.show(c, DONE_ID, done(c, Store(c), "before", length).build())
    }

    private fun done(c: Context, s: Store, channel: String, length: Long) =
        Alerts.builder(c, channel, s.tr("انتهى المؤقت", "Timer finished"), clock(length)).setCategory(Notification.CATEGORY_ALARM)
            // Alone in its group, as Android silences what it bundles.
            .setGroup("timer")

    private fun clock(ms: Long): String {
        val s = (ms + 999) / 1000
        return if (s < 3600) "%d:%02d".format(java.util.Locale.ENGLISH, s / 60, s % 60)
        else "%d:%02d:%02d".format(java.util.Locale.ENGLISH, s / 3600, s / 60 % 60, s % 60)
    }

    /**
     * The running or paused timer as a silent notice, gone with the timer. It counts down by itself, without this
     * process. Where the phone has Live Updates it asks to be one: then it shows as a chip and on the lock screen.
     */
    @Synchronized
    fun notice(c: Context) {
        val s = Store(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        val t = read(s)
        if (t == null || !s.bool(LIVE, true)) return nm.cancel(RUNNING_ID)
        nm.createNotificationChannel(NotificationChannel("timer_live", s.tr("المؤقت", "Timer"), NotificationManager.IMPORTANCE_LOW))
        fun action(ar: String, en: String, what: String) = Notification.Action.Builder(null, s.tr(ar, en), pending(c, what)).build()
        val left = t.left
        val b = Alerts.builder(c, "timer_live", if (left == null) s.tr("المؤقت", "Timer") else s.tr("المؤقت موقوف", "Timer paused"), clock(left ?: t.length))
            // The plain style: with any other the system may not take it as a Live Update.
            .setStyle(null).setAutoCancel(false).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH).setVisibility(Notification.VISIBILITY_PUBLIC)
        if (left == null) {
            b.setWhen(System.currentTimeMillis() + t.endsAt - SystemClock.elapsedRealtime()).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            b.addAction(action("إيقاف مؤقت", "Pause", PAUSE))
        } else {
            b.setShowWhen(false).addAction(action("متابعة", "Resume", RESUME))
            // Without a running clock the chip needs something short to say.
            if (Build.VERSION.SDK_INT >= 36) b.setShortCriticalText(clock(left))
        }
        b.addAction(action("إلغاء", "Stop", STOP))
        // By its name: the call for it came only with 16's second release.
        if (Build.VERSION.SDK_INT >= 36 && nm.canPostPromotedNotifications()) b.addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
        Alerts.show(c, RUNNING_ID, b.build())
    }

    fun act(c: Context, i: Intent) = when (i.action) {
        RING -> ring(c)
        QUIET -> quiet(c, i.getLongExtra("at", 0), i.getLongExtra("length", 0))
        PAUSE -> pause(c)
        RESUME -> resume(c)
        STOP -> stop(c)
        else -> Unit
    }
}

/** The timer's alarm and the buttons of its notice. */
class NotchAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = NotchTimer.act(context, intent)
}
