package dev.widfull.plugin

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.MediaStore
import android.view.KeyEvent
import dev.threepino.shizuku.ShizukuShell
import java.util.concurrent.Executors

object ActionExecutor {
    private val worker = Executors.newSingleThreadExecutor()

    @Volatile
    private var torchOn = false

    fun dismissIfConfigured(ctx: Context, always: Boolean = false) {
        val cfg = ConfigStore.load(ctx)
        if (always || cfg.dismissOnAction) {
            WidfullAccessibilityService.dismissOverlay(temporaryForWake = true)
            if (ctx is LockScreenActivity && ctx.isLockScreenMode()) {
                ctx.finish()
            }
        }
    }

    fun handleLockItemTap(ctx: Context, item: LockItem, isPreview: Boolean = false) {
        if (item.kind == "dismiss" || item.actionId == "dismiss_overlay") {
            if (isPreview && ctx is Activity) {
                ctx.finish()
            } else {
                dismissIfConfigured(ctx, always = true)
            }
            return
        }

        // Only apps, their shortcuts and the fingerprint icon ask for the unlock here. Where an action opens something that
        // needs it, Android asks by itself.
        val unlocks = item.kind == "app" || item.kind == "shortcut" || item.kind == "fingerprint"
        if (!isPreview) {
            // The overlay would cover the unlock screen
            dismissIfConfigured(ctx, always = unlocks)
        }

        when (item.kind) {
            "camera" -> launchSecureCamera(ctx)
            "action" -> runActionAsync(ctx, item.actionId, item.shellCommand) {}
            "app" -> UnlockActivity.launchApp(ctx, item.packageName, item.activityName)
            "shortcut" -> UnlockActivity.launchShortcut(ctx, item.packageName, item.shortcutId)
            "fingerprint" -> UnlockActivity.launchUnlock(ctx)
        }
    }

    fun launchSecureCamera(ctx: Context) {
        val secureIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching {
            ctx.startActivity(secureIntent)
        }.onFailure {
            val fallback = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { ctx.startActivity(fallback) }
        }
    }

    fun launchApp(ctx: Context, packageName: String, activityName: String = ""): Boolean {
        if (packageName.isBlank()) return false
        val intent = if (activityName.isNotBlank()) {
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(packageName, activityName)
            }
        } else {
            ctx.packageManager.getLaunchIntentForPackage(packageName)
        }
        if (intent == null) return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun dismissKeyguardAndRun(activity: Activity, onUnlocked: () -> Unit, onCancel: () -> Unit) {
        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isKeyguardLocked) {
            onUnlocked()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(
                activity,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        onUnlocked()
                    }

                    override fun onDismissCancelled() {
                        onCancel()
                    }

                    override fun onDismissError() {
                        onCancel()
                    }
                },
            )
        } else {
            onUnlocked()
        }
    }

    fun runActionAsync(
        ctx: Context,
        actionId: String,
        shellCommand: String,
        callback: (ShizukuShell.Result) -> Unit,
    ) {
        worker.execute {
            val result = runActionSync(ctx, actionId, shellCommand)
            callback(result)
        }
    }

    fun runActionSync(ctx: Context, actionId: String, shellCommand: String): ShizukuShell.Result {
        return when (actionId) {
            "dismiss_overlay" -> {
                dismissIfConfigured(ctx, always = true)
                ShizukuShell.Result(0, "overlay dismissed")
            }
            "camera" -> {
                launchSecureCamera(ctx)
                ShizukuShell.Result(0, "camera launched")
            }
            "flashlight" -> toggleTorch(ctx)
            "ringer" -> cycleRinger(ctx)
            "dnd" -> toggleDnd(ctx)
            "volume_up" -> adjustVolume(ctx, AudioManager.ADJUST_RAISE)
            "volume_down" -> adjustVolume(ctx, AudioManager.ADJUST_LOWER)
            "media_play_pause" -> pressMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "media_prev" -> pressMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "media_next" -> pressMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
            "wifi" -> toggleViaShizuku(ctx, "cmd wifi set-wifi-enabled", "settings get global wifi_on")
            "bluetooth" -> toggleBluetoothViaShizuku(ctx)
            "screenshot" -> {
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    WidfullAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                } else {
                    false
                }
                ShizukuShell.Result(if (ok) 0 else 1, if (ok) "ok" else "accessibility required")
            }
            "expand_shade" -> {
                val ok = WidfullAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
                ShizukuShell.Result(if (ok) 0 else 1, if (ok) "ok" else "accessibility required")
            }
            "lock_now" -> {
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    WidfullAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                } else {
                    false
                }
                ShizukuShell.Result(if (ok) 0 else 1, if (ok) "ok" else "accessibility required")
            }
            "shizuku_cmd" -> {
                if (ShizukuShell.state(ctx) != ShizukuShell.State.READY) {
                    ShizukuShell.Result(1, "Shizuku is not ready")
                } else {
                    ShizukuShell.sh(shellCommand)
                }
            }
            else -> ShizukuShell.Result(1, "unknown action: $actionId")
        }
    }

    private fun toggleTorch(ctx: Context): ShizukuShell.Result {
        return try {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val lens = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && lens == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull()
                ?: return ShizukuShell.Result(1, "no camera flash found")
            val next = !torchOn
            cm.setTorchMode(cameraId, next)
            torchOn = next
            ShizukuShell.Result(0, if (next) "torch on" else "torch off")
        } catch (t: Throwable) {
            logDiagWarning("action", "torch failed", t)
            ShizukuShell.Result(1, t.message ?: "torch failed")
        }
    }

    private fun cycleRinger(ctx: Context): ShizukuShell.Result {
        return try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val next = when (am.ringerMode) {
                AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                else -> AudioManager.RINGER_MODE_NORMAL
            }
            am.ringerMode = next
            ShizukuShell.Result(0, "ringer=$next")
        } catch (t: Throwable) {
            ShizukuShell.Result(1, t.message ?: "ringer toggle failed")
        }
    }

    private fun toggleDnd(ctx: Context): ShizukuShell.Result {
        return try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.isNotificationPolicyAccessGranted) {
                return ShizukuShell.Result(1, "DND permission not granted")
            }
            val next = if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                NotificationManager.INTERRUPTION_FILTER_PRIORITY
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
            nm.setInterruptionFilter(next)
            ShizukuShell.Result(0, "dnd=$next")
        } catch (t: Throwable) {
            ShizukuShell.Result(1, t.message ?: "dnd toggle failed")
        }
    }

    private fun adjustVolume(ctx: Context, dir: Int): ShizukuShell.Result {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
        return ShizukuShell.Result(0, "ok")
    }

    /** As a headset's button: Android gives it to the player in use, and it needs no permission. */
    private fun pressMediaKey(ctx: Context, key: Int): ShizukuShell.Result {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        return ShizukuShell.Result(0, "ok")
    }

    private fun toggleViaShizuku(ctx: Context, togglePrefix: String, readCmd: String): ShizukuShell.Result {
        if (ShizukuShell.state(ctx) != ShizukuShell.State.READY) {
            return ShizukuShell.Result(1, "Shizuku is not ready")
        }
        val current = ShizukuShell.sh(readCmd).output.trim()
        val next = if (current == "1") "disabled" else "enabled"
        return ShizukuShell.sh("$togglePrefix $next")
    }

    private fun toggleBluetoothViaShizuku(ctx: Context): ShizukuShell.Result {
        if (ShizukuShell.state(ctx) != ShizukuShell.State.READY) {
            return ShizukuShell.Result(1, "Shizuku is not ready")
        }
        val current = ShizukuShell.sh("settings get global bluetooth_on").output.trim()
        val cmd = if (current == "1") "cmd bluetooth_manager disable" else "cmd bluetooth_manager enable"
        return ShizukuShell.sh(cmd)
    }
}
