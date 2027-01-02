package dev.widfull.plugin

import android.app.KeyguardManager
import android.content.Context
import android.provider.Settings

/** Android's settings of what its lock screen shows of notifications, as they are when this is made. */
class LockContentSettings(context: Context) {
    private val resolver = context.contentResolver

    // On when it cannot be read is the safe side for hiding, not for showing nothing
    private val show = read("lock_screen_show_notifications", true)
    private val content = read("lock_screen_allow_private_notifications", false)
    val silent = read("lock_screen_show_silent_notifications", true)
    private val secure = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure != false

    private fun read(name: String, missing: Boolean): Boolean =
        runCatching { Settings.Secure.getInt(resolver, name, if (missing) 1 else 0) != 0 }.getOrDefault(missing)

    /** How much of what has [visibility], or [userVisibility] by the user's setting, may be shown. */
    fun shown(visibility: Int, userVisibility: Int): Shown =
        lockScreenShown(visibility, userVisibility, show, content, secure)
}
