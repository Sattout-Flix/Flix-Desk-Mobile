package com.flix.deskmobile.friend

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.ApplicationExitInfo
import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.animation.DecelerateInterpolator
import com.flix.deskmobile.R
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.notch.floating
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

/** How high it is, in dp, from its feet to its curl: small, middle, large, and later came very large and tiny. */
val FRIEND_SIZES = listOf(62, 84, 108, 140, 46)

/** With less than this in the battery it goes home. */
private const val WEAK = 20

private fun friendHigh(s: Store) = FRIEND_SIZES[s.int("friend_size", 1).coerceIn(FRIEND_SIZES.indices)]

/** Pixels of the screen for one of its own lengths. */
fun friendUnit(s: Store, density: Float) = (friendHigh(s) * density / 104 * 50).roundToInt() / 50f

/** What carries it down: the one it was given, or each time another. */
fun friendChute(s: Store) = friendDress(s).at("clothes.chute.kind").toString().takeIf { it != "none" && it != "null" } ?: Closet.shelves.first { it.key == "chute" }.kinds.random().key

/** Mishmish on the screen: a small window that goes where it goes, and one for the sheet it has pinned. */
class FriendService : Service(), Stage {
    companion object {
        @Volatile private var running = false
        private var me: FriendService? = null

        /** Somebody looks at its page, where it is to be seen anyway: there it is not on the screen as well, in front of the choices. */
        var visited = false
            set(value) { field = value; me?.judge() }

        fun allowed(c: Context) = Settings.canDrawOverlays(c)

        /** Starts or stops it as the setting says. Safe to call at any time. */
        fun sync(c: Context) {
            val intent = Intent(c, FriendService::class.java)
            if (!Store(c).bool("friend_on", false) || !allowed(c)) { if (running) c.stopService(intent); return }
            if (running || !c.getSystemService(UserManager::class.java).isUserUnlocked) return
            // Android may refuse a start from the background. Then the next call, at the latest on opening the app, does it.
            runCatching { c.startForegroundService(intent) }.onFailure { Log.w("FlixFriend", "not now: ${it.javaClass.simpleName}") }
        }

        /** Plugged in, or enough left. While power is saved it still comes, only quieter: somebody switched it on, and many save power all day. */
        private fun strong(c: Context) = c.getSystemService(BatteryManager::class.java).run { isCharging || getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) > WEAK }

        /** What keeps it away although it is switched on: 0 for a weak battery, or in how many minutes it is back. Null when nothing does. */
        fun away(c: Context): Int? = if (!strong(c)) 0 else me?.run { ((comes - SystemClock.elapsedRealtime()) / MINUTE.toFloat()).takeIf { !here && it > 0 }?.let { ceil(it).toInt() } }

        /** The notification it shares was changed or taken along by the other one. */
        fun renew(c: Context) { if (running) c.getSystemService(android.app.NotificationManager::class.java).notify(20, floating(c, Store(c))) }

        private const val WINDOW = LayoutParams.TYPE_APPLICATION_OVERLAY
        private const val MINUTE = 60_000L

        /** Where it stays once it was put somewhere: about there, on that height, or on the ground below. */
        const val NEARBY = 0
        const val LEVEL = 1
        const val FALLS = 2
        /** How far it goes from its place, in its own lengths. */
        private const val NEAR = 70f
    }

    private val handler = Handler(Looper.getMainLooper())
    override val store by lazy { Store(this) }
    private val screen: Context by lazy { createWindowContext(getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY), WINDOW, null) }
    private val windows by lazy { screen.getSystemService(WindowManager::class.java) }
    private val density get() = screen.resources.displayMetrics.density

    private var pack: Pack? = null
    private var actor: Actor? = null
    private var view: Body? = null
    private var note: Note? = null
    private var sheet: Bitmap? = null

    /** It is on its way or there, and not out of sight behind the edge. */
    private var here = false
    /** The screen is on, unlocked and not filled by a game or a film. */
    private var seen = false
    private var full = false
    private var greets = false
    /** When it comes back and when it wants to go, both in the time the phone was awake or asleep. */
    private var comes = 0L
    private var goes = Long.MAX_VALUE

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        val fine = runCatching { startForeground(20, floating(this, store), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0) }.isSuccess
        if (!fine || !allowed(this)) return stopSelf()
        // The adhan lives in the same process: should this crash again and again, it steps aside.
        if (crashes() >= 2) { store.set("friend_on", false); return stopSelf() }
        val made = Body()
        if (runCatching { windows.addView(made, made.params) }.isFailure) return stopSelf()
        view = made
        me = this
        measure()
        registerReceiver(power, IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_BATTERY_LOW); addAction(Intent.ACTION_BATTERY_OKAY)
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        })
        getSystemService(AppOpsManager::class.java).startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, packageName, permission)
        store.prefs.registerOnSharedPreferenceChangeListener(settings)
        greets = true
        dress()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "off") store.set("friend_on", false)
        if (view == null || !store.bool("friend_on", false)) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        me = null
        handler.removeCallbacksAndMessages(null)
        view?.let {
            unregisterReceiver(power)
            getSystemService(AppOpsManager::class.java).stopWatchingMode(permission)
            store.prefs.unregisterOnSharedPreferenceChangeListener(settings)
            runCatching { windows.removeViewImmediate(it) }
        }
        view = null
        note?.away()
        care?.away()
        actor?.end()
        pack?.end()
        // Whoever shares the notification says now that it is alone.
        com.flix.deskmobile.notch.NotchService.renew(this)
    }

    private fun crashes(): Int {
        val since = System.currentTimeMillis() - 60_000
        return getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 5)
            .count { it.timestamp > since && (it.reason == ApplicationExitInfo.REASON_CRASH || it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) }
    }

    private val settings = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "friend_on" -> if (!store.bool("friend_on", false)) stopSelf()
            "friend_dress", "friend_size" -> { handler.removeCallbacks(dresses); handler.postDelayed(dresses, 250) }
            // Its days show in its fur: there is no hurry with that.
            "friend_lived" -> { handler.removeCallbacks(dresses); handler.postDelayed(dresses, 3_000) }
            "friend_stays" -> { settle(); if (here && seen && view?.held == false) actor?.drop(view!!.feetX, view!!.feetY) }
            "friend_often" -> { goes = Long.MAX_VALUE; if (here) stay() else { comes = 0; judge() } }
            "friend_through" -> view?.touchable()
        }
    }

    private val permission = AppOpsManager.OnOpChangedListener { _, _ -> handler.post { if (!allowed(this)) { store.set("friend_on", false); stopSelf() } } }

    private val power = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) = judge() }

    private val dresses = Runnable { dress() }
    private var coming: Pack? = null

    /** Has its pictures drawn, or finds those of before, and comes. Until then it stays as it was. */
    private fun dress() {
        val told = friendTold(friendDress(store), Needs(store).lived())
        coming?.takeIf { it !== pack }?.end()
        coming = Pack.open(applicationContext, told, friendUnit(store, density), soon = pack == null || friendUnit(store, density) != unit || getSystemService(PowerManager::class.java).isInteractive) { new ->
            if (new == null || view == null || new !== coming) return@open
            val (x, y) = view!!.feetX to view!!.feetY
            actor?.end()
            pack?.end()
            pack = new
            measure()
            actor = Actor(new, this)
            view!!.fit(null)
            if (here) actor!!.drop(x, if (y > 0) minOf(y, floor) else floor).also { if (!seen) actor!!.stop() } else judge()
        }
    }

    // Whether.

    /** Somebody writes: the keyboard is where it would walk. */
    private fun typing() = runCatching { windows.currentWindowMetrics.windowInsets.isVisible(WindowInsets.Type.ime()) }.getOrDefault(false)

    private fun judge() {
        val want = getSystemService(PowerManager::class.java).isInteractive && !getSystemService(KeyguardManager::class.java).isKeyguardLocked && !full && !writes && !visited
        if (want != seen) {
            seen = want
            view?.shown()
            note?.shown(want)
            care?.away()
            if (!want) actor?.stop() else if (here) actor?.resume()
        }
        handler.removeCallbacks(watch)
        if (here || note != null || writes) handler.postDelayed(watch, if (writes) 1_500 else 1_200)
        handler.removeCallbacks(back)
        if (seen && !here) handler.postDelayed(back, (minOf(comes, noteDue()) - SystemClock.elapsedRealtime()).coerceIn(if (greets) 300 else 2_000, 30 * MINUTE))
    }

    /**
     * It would stand on the keys. Android tells a window that leaves the focus alone nothing of the keyboard, so it is
     * asked now and then, but only while something of this is on the screen, and not while that is off.
     */
    private var writes = false
    private val watch: Runnable = Runnable {
        if (!getSystemService(PowerManager::class.java).isInteractive) return@Runnable
        writes = typing()
        judge()
    }

    private val back = Runnable {
        val a = actor ?: return@Runnable
        if (here || !seen) return@Runnable
        // Looked at again later, without a clock that runs meanwhile.
        if (SystemClock.elapsedRealtime() < minOf(comes, noteDue()) || !strong(this) || typing()) return@Runnable again()
        here = true
        stay()
        judge()
        view?.shown()
        if (ValueAnimator.areAnimatorsEnabled()) a.come(greets) else a.appear(from + (to - from) * if (spot == null) 0.2f else 0.5f)
        greets = false
    }

    private fun again() { handler.removeCallbacks(back); handler.postDelayed(back, (minOf(comes, noteDue()) - SystemClock.elapsedRealtime()).coerceIn(20_000, 30 * MINUTE)) }

    /** For how long this time. */
    private fun stay() {
        val now = SystemClock.elapsedRealtime()
        goes = when (store.int("friend_often", 1)) { 0 -> Long.MAX_VALUE; 1 -> now + Random.nextLong(3 * MINUTE, 6 * MINUTE); else -> now + Random.nextLong(2 * MINUTE, 3 * MINUTE) }
    }

    override fun stays() = SystemClock.elapsedRealtime() < goes && strong(this)

    override val saves get() = getSystemService(PowerManager::class.java).isPowerSaveMode

    override fun gone() {
        here = false
        val now = SystemClock.elapsedRealtime()
        comes = now + when { now < goes -> MINUTE; store.int("friend_often", 1) == 1 -> Random.nextLong(7 * MINUTE, 13 * MINUTE); else -> Random.nextLong(35 * MINUTE, 60 * MINUTE) }
        view?.shown()
        judge()
    }

    // What it writes. The time of the next sheet is a time of day, so it outlives a restart.

    private fun noteDue(): Long {
        if (!store.bool("friend_note", true) || note != null) return Long.MAX_VALUE
        val at = store.prefs.getLong("friend_note_at", 0)
        val every = store.int("friend_note_every", 60) * MINUTE
        val now = System.currentTimeMillis()
        // The first one soon, so one sees what it is.
        val good = if (at == 0L || at > now + every) (now + if (at == 0L) 25_000 else every).also { store.prefs.edit().putLong("friend_note_at", it).apply() } else at
        return SystemClock.elapsedRealtime() + good - now
    }

    override fun paper(): Words? {
        if (noteDue() > SystemClock.elapsedRealtime()) return null
        store.prefs.edit().putLong("friend_note_at", System.currentTimeMillis() + store.int("friend_note_every", 60) * MINUTE).apply()
        return Words(this, pick(store))
    }

    override fun pinned(words: Words, x: Float, y: Float, wide: Float) {
        note?.away()
        val picture = sheet ?: BitmapFactory.decodeResource(resources, R.drawable.friend_sheet, BitmapFactory.Options().apply { inScaled = false }).also { sheet = it }
        note = Note(words, picture, x, y, wide)
        judge()
    }

    // Where.

    private var width = 1
    private var height = 1
    private var foot = 0
    /** Where it was put, if it stays there: its feet, in pixels of the screen. */
    private var spot: Pair<Float, Float>? = null
    override var unit = 1f
    override val wide get() = width.toFloat()
    override val from get() = spot?.takeIf { near }?.let { (it.first - NEAR * unit).coerceIn(edge, maxOf(edge, width - edge - NEAR * unit)) } ?: edge
    override val to get() = spot?.takeIf { near }?.let { (it.first + NEAR * unit).coerceIn(minOf(width - edge, edge + NEAR * unit), width - edge) } ?: (width - edge)
    override val floor get() = spot?.second ?: ground
    override val chute get() = if (stays == FALLS) friendChute(store) else null
    private val edge get() = Actor.EDGE * unit
    private val ground get() = (height - foot).toFloat()
    private val stays get() = store.int("friend_stays", NEARBY)
    private val near get() = stays == NEARBY

    private fun measure() {
        val m = windows.maximumWindowMetrics
        width = m.bounds.width(); height = m.bounds.height()
        foot = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
        unit = pack?.fine ?: friendUnit(store, density)
        settle()
    }

    /** The place is kept as a part of the screen, so it is there also after that was turned. */
    private fun settle() {
        val at = store.string("friend_spot", "").split(' ').mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 2 && stays != FALLS }
        spot = at?.let { (x, y) -> (x * width).coerceIn(edge, maxOf(edge, width - edge)) to high(y * ground) }
    }

    /** All of it stays on the screen. */
    private fun high(y: Float) = y.coerceIn(minOf(ground, 112 * unit), ground)

    /** It stays where somebody has let it go. */
    private fun put(x: Float, y: Float) {
        if (stays == FALLS) { actor?.drop(x, y); return }
        // Nearly on the ground is on the ground.
        val at = high(y).let { if (ground - it < 14 * density) ground else it }
        val text = "%.4f %.4f".format(java.util.Locale.ROOT, x.coerceIn(edge, maxOf(edge, width - edge)) / width, at / ground)
        store.prefs.edit().putString("friend_spot", text).apply()
        settle()
        actor?.drop(x, at)
    }

    private fun base(w: Int, h: Int) = LayoutParams(w, h, WINDOW, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).apply {
        @SuppressLint("RtlHardcoded")
        gravity = Gravity.TOP or Gravity.LEFT
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
        if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
    }

    override fun show(shot: Shot) { view?.show(shot) }

    /** Its window: just as large as what it does, with its feet in the middle of the lower edge. */
    @SuppressLint("ViewConstructor")
    private inner class Body : View(screen) {
        val params = base(1, 1).apply { title = "Mishmish"; flags = flags or LayoutParams.FLAG_NOT_TOUCHABLE; alpha = 0f }
        private var shot: Shot? = null
        private var clip: Clip? = null
        private var down = 0f
        var feetX = 0f
        var feetY = 0f
        var held = false
        private var grip = 0f to 0f
        private var began = 0f to 0f
        private val slop = ViewConfiguration.get(screen).scaledTouchSlop * 1.5f

        fun show(s: Shot) {
            shot = s
            if (s.held != held) return
            if (!s.held) { feetX = s.x; feetY = s.y }
            if (clip !== s.clip) fit(s.clip) else place()
            invalidate()
        }

        /** The room for that; only as much as it needs, for nothing below it can be touched. */
        fun fit(c: Clip?) {
            clip = c
            val p = pack ?: return
            val room = (if (c == null) p.usual else p.usual.with(c.room))
            val k = unit / p.fine
            params.width = ceil(room.half * k * 2).toInt()
            down = ceil(room.down * k)
            params.height = ceil(room.up * k).toInt() + down.toInt()
            place()
        }

        private fun place() {
            val (x, y) = (feetX - params.width / 2f).roundToInt() to (feetY + down - params.height).roundToInt()
            if (x == params.x && y == params.y && params.width == width && params.height == height) return
            params.x = x; params.y = y
            update()
        }

        private fun update() { if (isAttachedToWindow) runCatching { windows.updateViewLayout(this, params) } }

        fun shown() {
            val on = seen && here
            // Fully clear and untouchable counts as not there.
            params.alpha = if (!on) 0f else if (through()) getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch else 1f
            params.flags = if (on && !through()) params.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv() else params.flags or LayoutParams.FLAG_NOT_TOUCHABLE
            if (!here) { params.width = 1; params.height = 1; clip = null; shot = null }
            update()
        }

        fun touchable() = shown()

        private fun through() = store.bool("friend_through", false)

        override fun onDraw(canvas: Canvas) { shot?.draw(canvas, width / 2f, height - down, unit) }

        private val hold = Runnable {
            if (held || !pressed) return@Runnable
            pressed = false
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            menu()
        }
        private var pressed = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pressed = true
                    began = e.rawX to e.rawY
                    grip = feetX - e.rawX to feetY - e.rawY
                    handler.postDelayed(hold, ViewConfiguration.getLongPressTimeout() + 250L)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (pressed && !held && hypot(e.rawX - began.first, e.rawY - began.second) > slop) {
                        handler?.removeCallbacks(hold)
                        held = true
                        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        care?.away()
                        actor?.grab()
                    }
                    if (held) { feetX = e.rawX + grip.first; feetY = minOf(e.rawY + grip.second, ground); place() }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler?.removeCallbacks(hold)
                    if (held) {
                        held = false
                        // Put over the side of the screen it goes home for a while.
                        if (feetX < 0 || feetX > this@FriendService.width) { goes = 0; actor?.stop(); gone(); comes = SystemClock.elapsedRealtime() + 30 * MINUTE; judge() }
                        else put(feetX, feetY)
                    } else if (pressed && e.actionMasked == MotionEvent.ACTION_UP) {
                        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        actor?.ask("touch")
                    }
                    pressed = false
                }
            }
            return true
        }

        override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
            full = !insets.isVisible(WindowInsets.Type.statusBars())
            judge()
            return super.onApplyWindowInsets(insets)
        }

        override fun onConfigurationChanged(c: Configuration) {
            super.onConfigurationChanged(c)
            val (w, h) = this@FriendService.width to this@FriendService.height
            measure()
            if (w == this@FriendService.width && h == this@FriendService.height) return
            note?.turned()
            if (here) { actor?.drop(feetX * this@FriendService.width / w, floor); care?.away(); if (!seen) actor?.stop() }
        }
    }

    // What one can do for it, where it is.

    private var care: Care? = null

    private fun menu() {
        care?.away()
        care = Care()
        handler.postDelayed(closes, 7_000)
    }

    private val closes = Runnable { care?.away() }

    /** A small piece of glass with food, a bath, a ball and so on. It goes with the next touch, or by itself. */
    @SuppressLint("ViewConstructor")
    private inner class Care : View(screen) {
        private val all = listOf("eat_apricot" to "🍑", "eat_cookie" to "🍪", "eat_milk" to "🥛", "eat_candy" to "🍬", "ball" to "⚽", "wash" to "🛁", "trim" to "✂️", "sleep" to "😴", "leave" to "👋", "open" to "⚙️")
        private val names = if (store.english) listOf("Apricot", "Cookie", "Milk", "Candy", "Play", "Wash", "Cut", "Sleep", "Go", "Settings") else listOf("مشمش", "بسكوت", "حليب", "سكّرة", "لعب", "حمّام", "قصّ", "نوم", "روح", "إعدادات")
        private val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        private val cell = minOf(62 * density, (this@FriendService.width - 32 * density) / 5)
        private val margin = 8 * density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private var pressed = -1

        init {
            val (w, h) = (cell * 5 + margin * 2).toInt() to (cell * 2 + margin * 2).toInt()
            val at = view!!
            val above = at.feetY - 128 * unit - h
            val params = base(w, h).apply {
                title = "Mishmish menu"
                flags = flags or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                x = (at.feetX - w / 2f).coerceIn(margin, maxOf(margin, this@FriendService.width - w - margin)).roundToInt()
                y = (if (above > 40 * density) above else minOf(at.feetY + 10 * density, ground - h)).roundToInt()
            }
            contentDescription = store.tr("قائمة مشمش", "Mishmish’s menu")
            runCatching { windows.addView(this, params) }
            alpha = 0f
            animate().alpha(1f).setDuration(140)
        }

        /** From the right in Arabic. */
        private fun column(i: Int) = (i % 5).let { if (store.english) it else 4 - it }

        override fun onDraw(canvas: Canvas) {
            val r = 26 * density
            paint.color = if (dark) 0xF0171B26.toInt() else 0xF2FBFAF7.toInt()
            canvas.drawRoundRect(1f, 1f, width - 1f, height - 1f, r, r, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = density
            paint.color = if (dark) 0x40FFFFFF else 0x24000000
            canvas.drawRoundRect(1f, 1f, width - 1f, height - 1f, r, r, paint)
            paint.style = Paint.Style.FILL
            for (i in all.indices) {
                val (x, y) = margin + cell * (column(i) + 0.5f) to margin + cell * (i / 5)
                if (i == pressed) { paint.color = if (dark) 0x30FFFFFF else 0x18000000; canvas.drawCircle(x, y + cell / 2, cell * 0.48f, paint) }
                paint.color = if (dark) 0xFFF4F1EA.toInt() else 0xFF1B1E27.toInt()
                paint.textSize = 24 * density; paint.isFakeBoldText = false
                canvas.drawText(all[i].second, x, y + cell * 0.5f, paint)
                paint.textSize = 12 * density; paint.isFakeBoldText = true
                canvas.drawText(names[i], x, y + cell * 0.82f, paint)
            }
        }

        private fun cellAt(e: MotionEvent): Int {
            val (c, r) = ((e.x - margin) / cell).toInt() to ((e.y - margin) / cell).toInt()
            return if (e.x < margin || e.y < margin || c !in 0..4 || r !in 0..1) -1 else all.indices.first { column(it) == c && it / 5 == r }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> away()
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> { pressed = cellAt(e); invalidate() }
                MotionEvent.ACTION_UP -> { cellAt(e).takeIf { it >= 0 }?.let { performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); does(all[it].first) }; away() }
            }
            return true
        }

        private fun does(what: String) {
            when (what) {
                "open" -> runCatching { Alerts.open(this@FriendService, "friend").send() }
                "leave" -> { goes = 0; actor?.ask("leave") }
                else -> actor?.ask(what)
            }
        }

        fun away() {
            handler?.removeCallbacksAndMessages(null)
            this@FriendService.handler.removeCallbacks(closes)
            runCatching { windows.removeViewImmediate(this) }
            if (care === this) care = null
        }
    }

    /** The sheet on the glass. A touch takes it down, and it can be moved. */
    @SuppressLint("ViewConstructor")
    private inner class Note(private val words: Words, private val picture: Bitmap, x: Float, y: Float, wide: Float) : View(screen) {
        /** The picture is a little wider than the sheet in it, for the shadow. */
        private val margin = picture.width / 600f
        private val by = minOf(208 * density, this@FriendService.width * 0.62f) / SHEET
        private val across = SHEET * by * margin
        private val high = across * picture.height / picture.width
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val params = base(ceil(across).toInt(), 1).apply { title = "Mishmish note" }
        private val top: Float
        private val left: Float
        /** Where it was pinned, and how far it is from there to where it hangs. */
        private val start = Triple(x, y, wide / (SHEET * by))
        private var far = 0f
        private var falls = 0f
        private var move: ValueAnimator? = null
        private var gone = false

        init {
            // It hangs above it, where it is in nobody's way.
            left = (x - across / 2).coerceIn(0f, maxOf(0f, this@FriendService.width - across))
            val above = floor - (friendHigh(store) + 40) * density - high
            top = if (above >= 60 * density || floor + high > ground) above.coerceAtLeast(60 * density) else floor + 16 * density
            params.x = left.roundToInt(); params.y = top.roundToInt()
            params.height = ceil(maxOf(high, y + wide * high / across - top)).toInt()
            runCatching { windows.addView(this, params) }
            move = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 620; interpolator = DecelerateInterpolator(1.8f)
                addUpdateListener { far = it.animatedValue as Float; invalidate() }
                addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { far = 1f; if (!gone) { params.height = ceil(high).toInt(); update() } } })
                start()
            }
            store.int("friend_note_stays", 5).let { if (it > 0) handler?.postDelayed(leave, it * MINUTE) ?: this@FriendService.handler.postDelayed(leave, it * MINUTE) }
            contentDescription = words.saying.text + "، " + words.saying.who
        }

        private val leave get() = goAway
        private fun update() { if (isAttachedToWindow) runCatching { windows.updateViewLayout(this, params) } }

        fun shown(on: Boolean) {
            params.alpha = if (on) 1f else 0f
            params.flags = if (on) params.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv() else params.flags or LayoutParams.FLAG_NOT_TOUCHABLE
            update()
        }

        fun turned() {
            params.x = params.x.coerceIn(0, maxOf(0, this@FriendService.width - params.width))
            params.y = params.y.coerceIn(0, maxOf(0, (ground - high).toInt()))
            update()
        }

        override fun onDraw(canvas: Canvas) {
            val k = start.third + (1 - start.third) * far
            val cx = start.first - left + (across / 2 - (start.first - left)) * far
            val cy = start.second - top + (high / 2 - (start.second - top)) * far
            canvas.translate(cx, cy + falls * high * 0.4f)
            canvas.rotate(falls * 14f)
            canvas.scale(k * by, k * by)
            paint.alpha = ((1 - falls) * 255).toInt()
            if (falls > 0) canvas.saveLayerAlpha(-SHEET, -SHEET, SHEET, SHEET, paint.alpha)
            val s = SHEET * margin / picture.width
            canvas.save()
            canvas.scale(s, s)
            paint.alpha = 255
            canvas.drawBitmap(picture, -picture.width / 2f, -picture.height / 2f, paint)
            canvas.restore()
            canvas.rotate(Math.toDegrees(-0.035).toFloat())
            words.draw(canvas)
        }

        private var began = 0f to 0f
        private var from = 0 to 0
        private var moved = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (gone) return true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { began = e.rawX to e.rawY; from = params.x to params.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val (dx, dy) = e.rawX - began.first to e.rawY - began.second
                    if (abs(dx) + abs(dy) > ViewConfiguration.get(screen).scaledTouchSlop) moved = true
                    if (moved && far == 1f) {
                        params.x = (from.first + dx).roundToInt().coerceIn(-params.width / 3, this@FriendService.width - params.width * 2 / 3)
                        params.y = (from.second + dy).roundToInt().coerceIn(0, maxOf(0, (ground - high * 0.6f).toInt()))
                        update()
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) { performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); goAway.run() }
            }
            return true
        }

        /** It comes off its pin. */
        private val goAway: Runnable = Runnable {
            if (gone) return@Runnable
            gone = true
            move?.cancel()
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 380
                addUpdateListener { falls = it.animatedValue as Float; invalidate() }
                addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) = away() })
                start()
            }
        }

        fun away() {
            gone = true
            this@FriendService.handler.removeCallbacks(goAway)
            runCatching { windows.removeViewImmediate(this) }
            if (note === this) note = null
        }
    }
}
