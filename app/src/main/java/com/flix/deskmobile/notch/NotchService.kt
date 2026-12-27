package com.flix.deskmobile.notch

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.ApplicationExitInfo
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.flix.deskmobile.R
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.ui.ACCENT
import com.flix.deskmobile.ui.Notch
import com.flix.deskmobile.ui.notchPages
import com.flix.deskmobile.ui.raised
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The kind of window Notchi lives in. This one stays under the status bar's icons and gets no touches in its strip, but
 * it asks for nothing that banking apps object to. Another kind would only have to be named here.
 */
private const val WINDOW = LayoutParams.TYPE_APPLICATION_OVERLAY

/**
 * Where a finger is heard while closed, in dp: this far below the status bar and at least this wide around the hole. The
 * status bar keeps every touch in its own strip, and on some phones the whole pill lies in there.
 */
private const val LIP = 24
private const val WIDE = 72

/** The drawing asks for 24 dp around the glass; at rest its shadow needs only 8 of them, and the rest would block touches. */
private const val SPARE = 16

/**
 * The one notification Android asks for as long as something lies over other apps: Notchi and Mishmish share it.
 * Low, silent and without a dot. Android raises anything lower back to this for a service, so a small icon stays in the
 * status bar until the person sets this channel to "minimised" in the phone's settings.
 */
fun floating(c: Context, store: Store): Notification {
    c.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel("notch", store.tr("نوتشي ومشمش", "Notchi and Mishmish"), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false); setSound(null, null) })
    val (notch, friend) = (store.bool("notch_on", false) && NotchService.allowed(c)) to (store.bool("friend_on", false) && NotchService.allowed(c))
    val title = if (notch && friend) store.tr("نوتشي ومشمش يعملان", "Notchi and Mishmish are on") else if (friend) store.tr("مشمش على الشاشة", "Mishmish is on the screen") else store.tr("نوتشي يعمل", "Notchi is on")
    fun off(service: Class<*>, text: String) = Notification.Action.Builder(null, text, PendingIntent.getService(c, 20, Intent(c, service).setAction("off"), PendingIntent.FLAG_IMMUTABLE)).build()
    return Notification.Builder(c, "notch").setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentIntent(Alerts.open(c, if (friend && !notch) "friend" else "notch"))
        .setOngoing(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_SECRET).setColor(ACCENT.toInt()).apply {
            if (notch) addAction(off(NotchService::class.java, if (friend) store.tr("إيقاف نوتشي", "Notchi off") else store.tr("إيقاف", "Turn off")))
            if (friend) addAction(off(com.flix.deskmobile.friend.FriendService::class.java, if (notch) store.tr("إيقاف مشمش", "Mishmish off") else store.tr("إيقاف", "Turn off")))
        }.build()
}

/** Holds the window around the camera hole. What is drawn in it comes from ui/Notch.kt, what it shows from Feeds.kt. */
class NotchService : Service() {
    companion object {
        @Volatile private var running = false
        private var me: NotchService? = null

        /** Whether somebody could see it at this moment. */
        @Volatile var seen = false
            private set

        /** The notification it shares was changed or taken along by the other one. */
        fun renew(c: Context) { if (running) Quiet.renew(c) }

        fun allowed(c: Context) = Settings.canDrawOverlays(c)

        /** Starts or stops it as the setting says. Safe to call at any time. */
        fun sync(c: Context) {
            val intent = Intent(c, NotchService::class.java)
            if (!Store(c).bool("notch_on", false) || !allowed(c)) { if (running) c.stopService(intent); return }
            // Before the first unlock after a restart there is nothing to show yet; the call after it comes by itself.
            // The access that spares the notice may have come or gone since.
            me?.let { Quiet.settle(it, it.store) }
            if (running || !c.getSystemService(UserManager::class.java).isUserUnlocked) return
            Quiet.start(c, NotchService::class.java)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store by lazy { Store(this) }
    private val feeds by lazy { NotchFeeds(this, scope) }
    /** What leads to an app also closes the glass, which would otherwise stay on top of it and keep the back key. */
    private val actions by lazy {
        object : NotchActions by feeds {
            override fun openNote(key: String) { feeds.openNote(key); close() }
            override fun openApp(page: String) { feeds.openApp(page); close() }
        }
    }
    private val screen: Context by lazy {
        createWindowContext(getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY), WINDOW, null)
    }
    private val windows by lazy { screen.getSystemService(WindowManager::class.java) }
    private var frame: Frame? = null

    // What the drawing reads.
    private var place by mutableStateOf<Place?>(null)
    private var state by mutableStateOf(NotchState())
    private var event by mutableStateOf<NotchEvent?>(null)
    private var open by mutableStateOf(false)

    /** False while hidden: then nothing is composed at all, so nothing can tick or move. */
    private var drawn by mutableStateOf(false)

    // What the window goes by.
    private val showing = MutableStateFlow(false)
    private var full = false
    private var focused = false
    private var quiet = false

    /** The part of the screen the drawing needs, null while nothing is composed. */
    private var room: Rect? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        // Refused when Android restarts it at a moment it does not allow; sync() tries again later.
        val fine = Quiet.stand(this, store)
        if (!fine || !allowed(this)) return stopSelf()
        // The adhan lives in the same process: should Notchi crash again and again, it steps aside.
        if (crashes() >= 2) { store.set("notch_on", false); return stopSelf() }
        val made = Frame()
        if (runCatching { windows.addView(made, params()) }.isFailure) return stopSelf()
        frame = made
        me = this
        locate()
        registerReceiver(power, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) })
        ContextCompat.registerReceiver(this, home, IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), ContextCompat.RECEIVER_NOT_EXPORTED)
        getSystemService(AppOpsManager::class.java).startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, packageName, permission)
        store.prefs.registerOnSharedPreferenceChangeListener(settings)
        feeds.start()
        scope.launch { showing.collectLatest { if (it) feeds.state.collect { s -> state = s } } }
        scope.launch {
            feeds.events.collectLatest {
                // Nothing that can wait while the glass is open or somebody is writing.
                val wait = open && it !is NotchEvent.TimerDone ||
                    (it is NotchEvent.NewNote || it is NotchEvent.NewSong || it is NotchEvent.Charging || it is NotchEvent.Dhikr || it is NotchEvent.Headset) && typing()
                if (!showing.value || wait) return@collectLatest
                // How long it stays is up to the drawing. Only the same one again needs a gap to be noticed.
                if (event == it) { event = null; delay(50) }
                event = it
            }
        }
        judge()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "off") store.set("notch_on", false)
        // Whatever led here: it only runs with the setting on.
        if (frame == null || !store.bool("notch_on", false)) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        me = null
        seen = false
        handler.removeCallbacksAndMessages(null)
        frame?.let {
            feeds.stop()
            unregisterReceiver(power)
            unregisterReceiver(home)
            getSystemService(AppOpsManager::class.java).stopWatchingMode(permission)
            store.prefs.unregisterOnSharedPreferenceChangeListener(settings)
            it.animate().cancel()
            it.owner.end()
            runCatching { windows.removeViewImmediate(it) }
        }
        frame = null
        com.flix.deskmobile.friend.FriendService.renew(this)
        scope.cancel()
    }

    private val settings = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "notch_on" && !store.bool("notch_on", false)) stopSelf()
        if (key == "notch_dx" || key == "notch_dy") locate()
    }

    private val permission = AppOpsManager.OnOpChangedListener { _, _ ->
        handler.post { if (!allowed(this)) { store.set("notch_on", false); stopSelf() } }
    }

    private val power = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = judge()
    }

    /** HOME and recents: over the home screen neither the focus nor a touch would tell of them. */
    private val home = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = close()
    }

    private fun crashes(): Int {
        val since = System.currentTimeMillis() - 60_000
        return getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 5)
            .count { it.timestamp > since && (it.reason == ApplicationExitInfo.REASON_CRASH || it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) }
    }

    // Where and whether.

    private fun locate() {
        val found = Place.of(screen).moved(store, screen.resources.displayMetrics.density)
        if (found == place) return
        // Turned, or another resolution.
        place = found
        open = false
        event = null
        judge()
    }

    /** Shown only on an unlocked, lit screen whose status bar shows, and only with the hole in that bar: not when turned. */
    private fun judge() {
        val awake = getSystemService(PowerManager::class.java).isInteractive
        val free = !getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val want = awake && free && !full && place?.edge == Edge.TOP
        if (want != showing.value) if (want) show() else hide(fade = awake)
    }

    private fun show() {
        showing.value = true
        seen = true
        handler.removeCallbacks(sleep)
        frame?.owner?.to(Lifecycle.State.RESUMED)
        drawn = true
        apply()
        // Otherwise it appears as soon as the drawing has said how much room it needs.
        if (room != null) appear()
    }

    private fun appear() { frame?.run { if (alpha < 1f) animate().alpha(1f).setDuration(160).withEndAction(null) } }

    private fun hide(fade: Boolean) {
        showing.value = false
        seen = false
        open = false
        event = null
        val gone = Runnable { if (!showing.value) { drawn = false; apply(); handler.postDelayed(sleep, 100) } }
        frame?.animate()?.cancel()
        if (fade) frame?.animate()?.alpha(0f)?.setDuration(120)?.withEndAction(gone) else { frame?.alpha = 0f; gone.run() }
    }

    /** Stops Compose's clock, after the frame that emptied the window. */
    private val sleep = Runnable { frame?.owner?.to(Lifecycle.State.CREATED) }

    // Opening and closing.

    /** Whether somebody is writing. Asked only when it matters: Android does not tell a window that leaves the focus alone. */
    private fun typing() = runCatching { windows.currentWindowMetrics.windowInsets.isVisible(WindowInsets.Type.ime()) }.getOrDefault(false)

    private fun open() {
        if (open || !showing.value) return
        open = true
        focused = false
        // The back key would be nice to have, but not at the price of somebody's keyboard.
        quiet = typing()
        apply()
    }

    private fun close() {
        if (!open) return
        open = false
        // The app underneath gets its keys back at once, not only after the animation.
        apply()
    }

    // The window's size. The drawing says how much room it needs: before it moves enough for the whole way, afterwards
    // only what is left at the end. So the window is resized before and after a movement and not in every frame, and at
    // rest it lies over nothing but what it shows. A large window that lets touches through in its empty part would be
    // simpler, but Android refuses touches in other apps under any part of a foreign window, seen or not.

    private fun room(r: Rect) {
        room = r
        if (!showing.value) return
        apply()
        appear()
    }

    private fun dp(v: Int) = (v * screen.resources.displayMetrics.density).toInt()

    /** How high the opened glass may become. */
    private fun most(p: Place) = p.height * 7 / 10

    private fun size(): IntSize {
        val p = place
        val r = room
        if (p == null || r == null || !showing.value) return IntSize(1, 1)
        // The card's shadow and a greeting's light need the whole margin, the pill at rest does not.
        val spare = dp(SPARE).takeIf { r.bottom - it <= p.bar + dp(LIP) } ?: 0
        return IntSize(
            maxOf(span(p.hole.x, r.left + spare, r.right - spare, p.width), dp(WIDE)),
            closedHeight(ceil(r.bottom - spare).toInt(), p.bar, dp(LIP)).coerceAtMost(most(p)),
        )
    }

    @SuppressLint("RtlHardcoded")
    private fun params(): LayoutParams {
        val p = place
        val size = size()
        val focus = if (open && !quiet) 0 else LayoutParams.FLAG_NOT_FOCUSABLE
        // Touches outside only matter while open; otherwise every tap on the phone would wake this up.
        val touch = if (!showing.value) LayoutParams.FLAG_NOT_TOUCHABLE else if (open) LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else 0
        return LayoutParams(size.width, size.height, WINDOW,
            focus or touch or LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = if (p == null) 0 else start(p.hole.x, size.width, p.width)
            title = "Notchi"
            softInputMode = LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            // Fully clear and untouchable counts as not there, so a game or a video underneath is not marked as covered.
            alpha = if (showing.value) 1f else 0f
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            // The system would let it glide to its new place while the drawing is there already.
            if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
        }
    }

    private fun apply() {
        val frame = frame ?: return
        val new = params()
        val old = frame.layoutParams as LayoutParams
        if (old.width == new.width && old.height == new.height && old.x == new.x && old.y == new.y && old.flags == new.flags && old.alpha == new.alpha) return
        windows.updateViewLayout(frame, new)
    }

    @Composable
    private fun Drawing() {
        val p = place
        if (!drawn || p == null) return
        key(p) {
            DisposableEffect(Unit) { onDispose { room = null } }
            // The drawing always covers the same part of the screen, from its upper left corner; the window is only the
            // opening through which it is seen. Where that opening lies follows from its width in this very frame, so
            // nothing jumps when the window changes.
            Layout({ Notch(store, state, event, open, LocalDensity.current.raised(p.hole), actions, ::open, ::close, p.bar.toFloat(), onRoom = ::room) }) { parts, window ->
                val made = parts.map { it.measure(Constraints.fixed(p.width, most(p))) }
                layout(window.maxWidth, window.maxHeight) { made.forEach { it.place(-start(p.hole.x, window.maxWidth, p.width), 0) } }
            }
        }
    }

    /** The window's outermost view: hears what the drawing cannot. */
    private inner class Frame : FrameLayout(screen) {
        val owner = Owner()
        private var meant = false
        private val back = if (Build.VERSION.SDK_INT >= 33) OnBackInvokedCallback { goBack() } else null

        init {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            alpha = 0f
            addView(ComposeView(screen).apply { setContent { Drawing() } })
        }

        /** First the keyboard, then the glass. */
        private fun goBack() { if (focused && typing()) windowInsetsController?.hide(WindowInsets.Type.ime()) else close() }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (Build.VERSION.SDK_INT >= 33) findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, back!!)
        }

        override fun dispatchKeyEvent(e: KeyEvent): Boolean {
            if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
            if (e.action == KeyEvent.ACTION_UP) goBack()
            return true
        }

        /** The shade was pulled down, or another app came to the front. */
        override fun onWindowFocusChanged(has: Boolean) {
            super.onWindowFocusChanged(has)
            // A loss that belongs to the closing before may come late, when it is open again already.
            if (!has && focused) close()
            focused = has
        }

        override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
            full = !insets.isVisible(WindowInsets.Type.statusBars())
            locate()
            judge()
            return super.onApplyWindowInsets(insets)
        }

        override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); locate() }

        override fun dispatchTouchEvent(e: MotionEvent): Boolean {
            // While one writes in it, the keys lie outside as well.
            if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { if (!focused || !typing()) close(); return true }
            return super.dispatchTouchEvent(e)
        }

        /**
         * Only touches the drawing has no use for come here: beside the glass, or on the lip below a small pill. Where the
         * finger came down counts, so that pulling at the lip opens it too.
         */
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val p = place ?: return true
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                // While it closes the window is still large, and what lies far from the hole is not meant for it.
                meant = open || e.rawY <= p.bar + dp(LIP) && abs(e.rawX - p.hole.x) <= dp(WIDE)
            }
            // With every page switched off there is nothing to open but the place where they are switched on.
            if (e.actionMasked == MotionEvent.ACTION_UP && meant) if (open) close() else if (notchPages(store).isEmpty()) actions.openApp("notch") else open()
            return true
        }
    }

    /** What Compose expects of an activity, for a window without one. */
    private class Owner : SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = saved.savedStateRegistry
        override val viewModelStore = ViewModelStore()

        init { saved.performRestore(null); registry.currentState = Lifecycle.State.CREATED }

        fun to(state: Lifecycle.State) { registry.currentState = state }
        fun end() { registry.currentState = Lifecycle.State.DESTROYED; viewModelStore.clear() }
    }
}
