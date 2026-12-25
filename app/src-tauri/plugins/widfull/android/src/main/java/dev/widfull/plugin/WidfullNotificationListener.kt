package dev.widfull.plugin

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArraySet

data class NotifSummary(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTime: Long,
)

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

        fun currentNotifications(ctx: Context, limit: Int): List<NotifSummary> {
            val svc = instance ?: return emptyList()
            val active = runCatching { svc.activeNotifications }.getOrNull() ?: return emptyList()
            val pm = ctx.packageManager
            return active
                .asSequence()
                .filter { sbn ->
                    val flags = sbn.notification.flags
                    (flags and Notification.FLAG_GROUP_SUMMARY) == 0
                }
                .sortedByDescending { it.postTime }
                .take(limit)
                .map { sbn -> toSummary(pm, sbn) }
                .toList()
        }

        private fun toSummary(pm: android.content.pm.PackageManager, sbn: StatusBarNotification): NotifSummary {
            val extras = sbn.notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val appLabel = runCatching {
                val info = pm.getApplicationInfo(sbn.packageName, 0)
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(sbn.packageName)
            return NotifSummary(
                key = sbn.key,
                packageName = sbn.packageName,
                appLabel = appLabel,
                title = title.ifBlank { appLabel },
                text = text,
                postTime = sbn.postTime,
            )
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
