package com.flix.deskmobile.notch

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import com.flix.deskmobile.Store

/**
 * Notchi and Mishmish without the notice in the status bar. Android asks for that notice from everything that runs on by
 * itself. With the access to notifications, though, the system stays connected to [NotchListener] and so keeps this
 * process of its own accord: then both are ordinary services and nothing has to be shown. Without the access the notice
 * stays, or Android would end them a minute after the screen goes dark.
 */
object Quiet {
    fun on(c: Context) = NotchListener.allowed(c)

    /** Something is there that lives by the listener, so it is not to be let go. */
    fun needed(c: Context) = on(c) && Store(c).let { it.bool("notch_on", false) || it.bool("friend_on", false) }

    private val loud = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** Android may refuse either from the background. Then the next call, at the latest on opening the app, does it. */
    fun start(c: Context, service: Class<out Service>) {
        val intent = Intent(c, service)
        if (on(c)) {
            if (NotchListener.live == null) NotchListener.connect(c)
            if (runCatching { c.startService(intent) != null }.getOrDefault(false)) return
        }
        loud += service.name
        runCatching { c.startForegroundService(intent) }.onFailure { loud -= service.name; Log.w("FlixNotch", "not now: ${it.javaClass.simpleName}") }
    }

    /** With or without the notice, as things are now. False when Android does not let it run. */
    fun stand(s: Service, store: Store): Boolean {
        val quiet = on(s)
        // Whoever was started with the promise of a notice has to keep it, if only for a moment; Android waits before it shows one.
        if (quiet && !loud.remove(s.javaClass.name)) { s.stopForeground(Service.STOP_FOREGROUND_REMOVE); return true }
        loud -= s.javaClass.name
        val fine = runCatching { s.startForeground(20, floating(s, store), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0) }.isSuccess
        if (quiet && fine) s.stopForeground(Service.STOP_FOREGROUND_REMOVE)
        return fine || quiet
    }

    /** The access may have come or gone since it started. */
    fun settle(s: Service, store: Store) { if (on(s) == (s.foregroundServiceType != ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE)) stand(s, store) }

    /** The notice they share was changed or taken along by the other one. */
    fun renew(c: Context) { if (!on(c)) c.getSystemService(NotificationManager::class.java).notify(20, floating(c, Store(c))) }
}
