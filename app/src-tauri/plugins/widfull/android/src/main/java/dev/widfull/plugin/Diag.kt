package dev.widfull.plugin

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import dev.threepino.diag.CrashHandler
import dev.threepino.diag.DeviceState
import dev.threepino.diag.DiagSections
import dev.threepino.diag.NativeLog
import dev.threepino.shizuku.ShizukuShell

/**
 * Shared initialization and native diagnostic section registration for Widfull.
 * Safe to invoke from the Tauri plugin and from background services.
 */
object Diag {
    private const val APP_ID = "widfull"

    @Volatile private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext ?: context
            runCatching {
                NativeLog.init(appCtx, APP_ID)
                CrashHandler.install(appCtx.filesDir, APP_ID, DeviceState.appVersion(appCtx))
                DiagSections.register("widfull") { ctx -> describeState(ctx) }
            }
            initialized = true
        }
    }

    private fun describeState(context: Context): String {
        val cfg = ConfigStore.load(context)
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        val cameraGranted =
            context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val items = cfg.lockscreen.items
        return listOf(
            "enabled=${cfg.enabled}",
            "overlay_mode=${cfg.overlayMode}",
            "accessibility_enabled=${WidfullAccessibilityService.isEnabledInSettings(context)}",
            "accessibility_running=${WidfullAccessibilityService.isRunning()}",
            "notification_listener_enabled=${WidfullNotificationListener.isEnabled(context)}",
            "overlay_permission=${Settings.canDrawOverlays(context)}",
            "battery_unrestricted=$batteryUnrestricted",
            "camera_permission=$cameraGranted",
            "shizuku_state=${ShizukuShell.state(context).code}",
            "lockscreen_item_count=${items.size}",
            "app_item_count=${items.count { it.kind == "app" }}",
            "widget_item_count=${items.count { it.kind == "app_widget" }}",
            "action_item_count=${items.count { it.kind == "action" }}",
            "udfps_cutout_enabled=${cfg.udfpsCutout.enabled}",
        ).joinToString("\n")
    }
}
