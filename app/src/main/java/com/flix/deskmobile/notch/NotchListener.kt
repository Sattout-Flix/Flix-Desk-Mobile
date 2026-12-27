package com.flix.deskmobile.notch

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * The door to the notifications; the same permission also opens the music players.
 * It keeps nothing and writes nothing: whatever comes in goes to [NotchFeeds], or nowhere.
 */
class NotchListener : NotificationListenerService() {
    companion object {
        /** Set while the system is connected to it. */
        @Volatile var live: NotchListener? = null
            private set

        fun name(c: Context) = ComponentName(c, NotchListener::class.java)

        fun allowed(c: Context): Boolean =
            c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(name(c))

        /** The system page with the switch for exactly this listener. */
        fun page(c: Context): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, name(c).flattenToString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Asks to be connected, after [close] or an update of the app. Fails quietly without the permission. */
        fun connect(c: Context) { runCatching { requestRebind(name(c)) } }

        /**
         * After an update the system can believe it is connected when it is not, and then ignores [connect].
         * Letting go first clears that up.
         */
        fun reconnect(c: Context) {
            if (Build.VERSION.SDK_INT >= 34) runCatching { requestUnbind(name(c)) }
            connect(c)
        }

        /** Nobody wants the notifications: the system stops sending them at all, unless the connection is what keeps Notchi or Mishmish there ([Quiet]). Then they are dropped unread. */
        fun close() { runCatching { live?.takeIf { !Quiet.needed(it) }?.requestUnbind() } }
    }

    override fun onListenerConnected() {
        live = this
        // The system connects by itself after a restart or an update, whether Notchi is on or not.
        if (NotchFeeds.live?.wantsNotes == true) NotchFeeds.live?.connected() else close()
        // Android ended the process and has just brought it back for this.
        if (Quiet.needed(this)) { NotchService.sync(this); com.flix.deskmobile.friend.FriendService.sync(this) }
    }

    override fun onListenerDisconnected() {
        if (live === this) live = null
        NotchFeeds.live?.disconnected()
    }

    override fun onNotificationPosted(n: StatusBarNotification, ranks: RankingMap) { NotchFeeds.live?.posted(n, ranks) }

    override fun onNotificationRemoved(n: StatusBarNotification, ranks: RankingMap) { NotchFeeds.live?.removed(n.key) }
}
