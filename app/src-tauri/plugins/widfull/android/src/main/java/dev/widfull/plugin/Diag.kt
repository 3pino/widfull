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
import java.io.File

/** Returns the root exception class name without its message, so user data cannot leak into logs. */
internal fun exceptionType(error: Throwable): String {
    val root = error.cause ?: error
    return root.javaClass.simpleName.ifEmpty { error.javaClass.simpleName }.ifEmpty { "Exception" }
}

/** Logs a warning to NativeLog with only the exception class name (never its message or stack). */
internal fun logDiagWarning(scope: String, message: String, error: Throwable) {
    NativeLog.w(scope, "$message: ${exceptionType(error)}")
}

/**
 * Shared initialization and native diagnostic section registration for Widfull.
 * Safe to invoke from the Tauri plugin and from background services.
 */
object Diag {
    private const val APP_ID = "widfull"

    @Volatile private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext ?: context
        runCatching {
            initWith(
                initNativeLog = { NativeLog.init(appCtx, APP_ID) },
                filesDir = appCtx.filesDir,
                appVersion = DeviceState.appVersion(appCtx),
            )
        }
    }

    internal fun initWith(
        initNativeLog: () -> Unit,
        filesDir: File,
        appVersion: String,
        sectionProvider: (Context) -> String? = ::describeState,
    ): Boolean {
        if (initialized) return false
        synchronized(this) {
            if (initialized) return false
            runCatching {
                initNativeLog()
                CrashHandler.install(filesDir, APP_ID, appVersion)
                DiagSections.register(APP_ID, sectionProvider)
            }
            initialized = true
            return true
        }
    }

    internal fun resetForTest() {
        synchronized(this) {
            initialized = false
        }
    }

    internal fun formatState(
        cfg: WidfullConfig,
        settingsReadable: Boolean,
        accessibilityEnabled: Boolean,
        accessibilityRunning: Boolean,
        notificationListenerEnabled: Boolean,
        overlayPermission: Boolean,
        batteryUnrestricted: Boolean,
        cameraGranted: Boolean,
        shizukuState: String,
    ): String {
        val items = cfg.lockscreen.items
        return listOf(
            "enabled=${cfg.enabled}",
            "settings_readable=$settingsReadable",
            "overlay_mode=${cfg.overlayMode}",
            "accessibility_enabled=$accessibilityEnabled",
            "accessibility_running=$accessibilityRunning",
            "notification_listener_enabled=$notificationListenerEnabled",
            "overlay_permission=$overlayPermission",
            "battery_unrestricted=$batteryUnrestricted",
            "camera_permission=$cameraGranted",
            "shizuku_state=$shizukuState",
            "lockscreen_item_count=${items.size}",
            "app_item_count=${items.count { it.kind == "app" }}",
            "widget_item_count=${items.count { it.kind == "app_widget" }}",
            "action_item_count=${items.count { it.kind == "action" }}",
            "udfps_cutout_enabled=${cfg.udfpsCutout.enabled}",
            "udfps_sensor=${cfg.udfpsCutout.sensor?.let { "${it.x},${it.y},${it.radius}" } ?: "none"}",
        ).joinToString("\n")
    }

    private fun describeState(context: Context): String {
        val (cfg, settingsReadable) = ConfigStore.loadWithStatus(context.filesDir)
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        val cameraGranted =
            context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        return formatState(
            cfg = cfg,
            settingsReadable = settingsReadable,
            accessibilityEnabled = WidfullAccessibilityService.isEnabledInSettings(context),
            accessibilityRunning = WidfullAccessibilityService.isRunning(),
            notificationListenerEnabled = WidfullNotificationListener.isEnabled(context),
            overlayPermission = Settings.canDrawOverlays(context),
            batteryUnrestricted = batteryUnrestricted,
            cameraGranted = cameraGranted,
            shizukuState = ShizukuShell.state(context).code,
        )
    }
}
