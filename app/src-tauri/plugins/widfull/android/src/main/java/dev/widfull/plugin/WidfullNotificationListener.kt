package dev.widfull.plugin

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArraySet

/** A notification in the system's list, with what the user set for it. */
data class ActiveNotification(val sbn: StatusBarNotification, val userVisibility: Int, val silent: Boolean)

class WidfullNotificationListener : NotificationListenerService() {
    companion object {
        @Volatile
        private var instance: WidfullNotificationListener? = null
        private val listeners = CopyOnWriteArraySet<() -> Unit>()

        fun addChangeListener(listener: () -> Unit) {
            listeners.add(listener)
        }

        fun removeChangeListener(listener: () -> Unit) {
            listeners.remove(listener)
        }

        fun isEnabled(ctx: Context): Boolean {
            if (instance != null) return true
            val enabled = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
            val target = ComponentName(ctx, WidfullNotificationListener::class.java)
            return enabled.split(':').any { raw ->
                val trimmed = raw.trim()
                trimmed.equals(target.flattenToString(), ignoreCase = true) ||
                    trimmed.equals(target.flattenToShortString(), ignoreCase = true) ||
                    ComponentName.unflattenFromString(trimmed) == target
            }
        }

        /** In the system's order, without the minimized ones, which its lock screen leaves out. */
        fun active(): List<ActiveNotification> {
            val svc = instance ?: return emptyList()
            val list = runCatching { svc.activeNotifications }.getOrNull() ?: return emptyList()
            val rankings = svc.currentRanking
            val ranking = NotificationListenerService.Ranking()
            return list
                .mapNotNull { sbn ->
                    val ranked = rankings.getRanking(sbn.key, ranking)
                    if (ranked && ranking.importance <= NotificationManager.IMPORTANCE_MIN) return@mapNotNull null
                    val ofChannel = if (ranked) ranking.channel?.lockscreenVisibility else null
                    // What the user set for the whole app, else for the channel
                    val ofApp = if (ranked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        ranking.lockscreenVisibilityOverride
                    } else {
                        NotificationListenerService.Ranking.VISIBILITY_NO_OVERRIDE
                    }
                    val visibility = if (ofApp != NotificationListenerService.Ranking.VISIBILITY_NO_OVERRIDE) {
                        ofApp
                    } else {
                        ofChannel ?: ofApp
                    }
                    val silent = ranked && ranking.importance < NotificationManager.IMPORTANCE_DEFAULT
                    (if (ranked) ranking.rank else Int.MAX_VALUE) to ActiveNotification(sbn, visibility, silent)
                }
                .sortedBy { it.first }
                .map { it.second }
        }

        fun find(key: String): StatusBarNotification? =
            runCatching { instance?.activeNotifications }.getOrNull()?.firstOrNull { it.key == key }

        fun dismiss(keys: List<String>) {
            runCatching { instance?.cancelNotifications(keys.toTypedArray()) }
                .onFailure { logDiagWarning("notif-listener", "cannot dismiss", it) }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Diag.init(this)
        dev.threepino.diag.NativeLog.i("notif-listener", "connected")
        instance = this
        notifyListeners()
    }

    override fun onListenerDisconnected() {
        dev.threepino.diag.NativeLog.i("notif-listener", "disconnected")
        if (instance === this) instance = null
        super.onListenerDisconnected()
        notifyListeners()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        notifyListeners()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        notifyListeners()
    }

    private fun notifyListeners() {
        listeners.forEach { runCatching { it() } }
    }
}
