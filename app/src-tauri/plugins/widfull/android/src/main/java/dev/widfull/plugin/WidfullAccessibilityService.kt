package dev.widfull.plugin

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class WidfullAccessibilityService : AccessibilityService() {
    companion object {
        private const val QUICK_CYCLE_MS = 3000L
        private const val LAID_OUT_MS = 500L

        @Volatile
        private var instance: WidfullAccessibilityService? = null

        fun isRunning(): Boolean = instance != null

        fun isEnabledInSettings(ctx: Context): Boolean {
            if (instance != null) return true
            val enabled = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val target = ComponentName(ctx, WidfullAccessibilityService::class.java)
            return enabled.split(':').any { raw ->
                val trimmed = raw.trim()
                trimmed.equals(target.flattenToString(), ignoreCase = true) ||
                    trimmed.equals(target.flattenToShortString(), ignoreCase = true) ||
                    ComponentName.unflattenFromString(trimmed) == target
            }
        }

        fun dismissOverlay(temporaryForWake: Boolean = true) {
            instance?.dismissInternal(temporaryForWake)
        }

        fun performGlobal(action: Int): Boolean {
            return instance?.performGlobalAction(action) ?: false
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    /** Takes in what changed in the shared copy of the settings while the app's screen is not open */
    private val settingsWorker = Executors.newSingleThreadExecutor()
    private val overlayViews = mutableListOf<View>()
    private var wm: WindowManager? = null

    @Volatile
    private var suppressedForWake = false
    private var lastScreenOnAtMs = 0L
    private var lastScreenOffAtMs = 0L
    private var quickOffDuringWake = false
    private var consumedKeyDownCode: Int? = null
    /** The last description of the windows in the log: the same one is not written again */
    private var loggedShown = ""
    private var logShown: Runnable? = null

    private val configListener: (WidfullConfig) -> Unit = {
        mainHandler.post {
            if (!suppressedForWake) syncLockScreenState()
        }
    }

    private val notifListener: () -> Unit = {
        mainHandler.post {
            if (overlayViews.isNotEmpty() && !suppressedForWake) {
                syncLockScreenState()
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val now = SystemClock.elapsedRealtime()
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    logLockScreen("screen off")
                    loggedShown = ""
                    removeOverlay()
                    consumedKeyDownCode = null
                    quickOffDuringWake = lastScreenOnAtMs > 0L && (now - lastScreenOnAtMs) in 150L..QUICK_CYCLE_MS
                    lastScreenOffAtMs = now
                    suppressedForWake = false
                    // Before the lock screen is shown again. The config listener applies what changed
                    val app = applicationContext
                    settingsWorker.execute { ConfigStore.sync(app) }
                }
                Intent.ACTION_SCREEN_ON -> {
                    logLockScreen("screen on locked=${isLocked()}")
                    lastScreenOnAtMs = now
                    val cfg = ConfigStore.load(this@WidfullAccessibilityService)
                    val rapidCycle = cfg.dismissOnPowerCycle &&
                        quickOffDuringWake &&
                        lastScreenOffAtMs > 0L &&
                        (now - lastScreenOffAtMs) <= QUICK_CYCLE_MS
                    quickOffDuringWake = false
                    if (rapidCycle) {
                        suppressedForWake = true
                        removeOverlay()
                    } else {
                        suppressedForWake = false
                        syncLockScreenState()
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    logLockScreen("unlocked")
                    suppressedForWake = false
                    quickOffDuringWake = false
                    consumedKeyDownCode = null
                    removeOverlay()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Diag.init(this)
        dev.threepino.diag.NativeLog.i("accessibility", "connected")
        instance = this
        // Back after Offsave's pause, whether or not its message came
        OffsavePause.resume(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ConfigStore.addListener(configListener)
        WidfullNotificationListener.addChangeListener(notifListener)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        // Exported: SystemUI, which sends USER_PRESENT, is not the system's own UID, so a receiver which is not
        // exported never gets it and the overlay stays after unlocking. Only the system can send these three.
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        syncLockScreenState()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // State is driven by screen/keyguard broadcasts and config listeners.
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.onKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_UP && consumedKeyDownCode == code) {
            consumedKeyDownCode = null
            return true
        }
        if (overlayViews.isEmpty()) {
            return super.onKeyEvent(event)
        }
        val cfg = ConfigStore.load(this)
        if (!cfg.dismissOnVolumeKey) {
            return super.onKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            consumedKeyDownCode = code
            dismissInternal(temporaryForWake = true)
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The screen turned or changed its size: the windows are placed by pixels
        if (overlayViews.isNotEmpty() && !suppressedForWake) syncLockScreenState()
    }

    override fun onInterrupt() {
        dev.threepino.diag.NativeLog.w("accessibility", "interrupted")
        removeOverlay()
    }

    override fun onDestroy() {
        dev.threepino.diag.NativeLog.i("accessibility", "destroyed")
        ConfigStore.removeListener(configListener)
        WidfullNotificationListener.removeChangeListener(notifListener)
        runCatching { unregisterReceiver(screenReceiver) }
        removeOverlay()
        WidgetHostBridge.stopListening(this)
        if (instance === this) instance = null
        settingsWorker.shutdown()
        super.onDestroy()
    }

    private fun dismissInternal(temporaryForWake: Boolean) {
        mainHandler.post {
            if (temporaryForWake) {
                suppressedForWake = true
            }
            removeOverlay()
        }
    }

    private fun isLocked(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isKeyguardLocked
    }

    private fun syncLockScreenState() {
        val cfg = ConfigStore.load(this)
        if (!cfg.enabled || !isLocked() || suppressedForWake) {
            removeOverlay()
            return
        }
        if (cfg.usesActivity) {
            logLockScreen("shown by the activity")
            removeOverlay()
            LockScreenActivity.launchLockScreen(this)
            return
        }
        showOverlay(cfg)
    }

    private fun showOverlay(cfg: WidfullConfig) {
        val manager = wm ?: return
        removeOverlay()

        val dm = resources.displayMetrics
        val widthPx = dm.widthPixels
        val heightPx = dm.heightPixels

        // Where the sensor is: items there pass touches. Once it is registered, nothing is drawn over it either
        val sensor = if (cfg.udfpsCutout.enabled) cfg.udfpsCutout.circle(this) else null
        val hole = sensor?.takeIf { cfg.udfpsCutout.sensor != null }

        // 1) Non-touchable solid/dimmed backdrop so UDFPS and system gestures underneath always receive touches.
        val alpha = (cfg.backgroundDim * 255 / 100).coerceIn(0, 255)
        val backdrop = BackdropView(this, Color.argb(alpha, 10, 12, 16), hole)
        val backdropParams = baseOverlayParams(
            width = WindowManager.LayoutParams.MATCH_PARENT,
            height = WindowManager.LayoutParams.MATCH_PARENT,
            touchable = false,
        )
        // Told of a touch which no item took, so that the log says it went below (without where it was)
        backdropParams.flags = backdropParams.flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        backdrop.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) logLockScreen("touch went below")
            false
        }
        val windows = mutableListOf<Triple<String, Boolean, View>>()
        runCatching { manager.addView(backdrop, backdropParams) }
            .onSuccess { overlayViews.add(backdrop) }
            .onFailure { logDiagWarning("accessibility", "failed to add backdrop overlay", it) }

        // 2) Per-item overlay windows positioned on the grid; non-interactive items remain touch-transparent.
        val padH = LockScreenViewBuilder.dp(this, 16)
        val padTop = LockScreenViewBuilder.dp(this, 48)
        val padBottom = LockScreenViewBuilder.dp(this, 36)
        val gridW = (widthPx - padH * 2).coerceAtLeast(100)
        val gridH = (heightPx - padTop - padBottom).coerceAtLeast(200)
        val cols = cfg.lockscreen.columns.coerceAtLeast(1)
        val rows = cfg.lockscreen.rows.coerceAtLeast(1)
        val cellW = gridW / cols
        val cellH = gridH / rows
        val gap = LockScreenViewBuilder.dp(this, 8)

        for (item in cfg.lockscreen.items) {
            val itemW = (cellW * item.colSpan - gap).coerceAtLeast(LockScreenViewBuilder.dp(this, 40))
            val itemH = (cellH * item.rowSpan - gap).coerceAtLeast(LockScreenViewBuilder.dp(this, 40))
            val x = padH + cellW * item.col + gap / 2
            val y = padTop + cellH * item.row + gap / 2

            val touchesSensor = sensor?.touches(x, y, itemW, itemH) == true
            val touchable = item.kind != "clock" &&
                item.kind != "notifications" &&
                !(item.kind == "fingerprint" && cfg.udfpsCutout.enabled) &&
                !touchesSensor

            // The fingerprint item is a mark without a background, put there on purpose
            val itemHole = hole?.takeIf { item.kind != "fingerprint" && it.touches(x, y, itemW, itemH) }
            val view = ItemFrame(this, itemHole) { event ->
                logLockScreen(LockScreenLog.taken(item.kind, event.rawX, event.rawY, sensor))
            }.apply {
                addView(
                    LockScreenViewBuilder.buildItemView(this@WidfullAccessibilityService, item, itemW, itemH),
                    FrameLayout.LayoutParams(itemW, itemH),
                )
            }
            val params = baseOverlayParams(itemW, itemH, touchable).apply {
                gravity = Gravity.TOP or Gravity.START
                this.x = x
                this.y = y
                // x and y are the screen's, also with a navigation bar at the side
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
            }
            runCatching { manager.addView(view, params) }
                .onSuccess {
                    overlayViews.add(view)
                    windows.add(Triple(item.kind, touchable, view))
                }
                .onFailure { logDiagWarning("accessibility", "failed to add item overlay kind=${item.kind}", it) }
        }

        // Once the windows are laid out: where they really are
        logShown?.let(mainHandler::removeCallbacks)
        logShown = Runnable {
            val placed = windows.map { (kind, touchable, view) -> LockScreenLog.placed(kind, touchable, view) }
            val line = LockScreenLog.shown(Screen.of(this), sensor, cfg.udfpsCutout.sensor != null, placed)
            if (line != loggedShown) {
                loggedShown = line
                logLockScreen(line)
            }
        }.also { mainHandler.postDelayed(it, LAID_OUT_MS) }
    }

    private fun logLockScreen(message: String) = dev.threepino.diag.NativeLog.i("lockscreen", message)

    private fun baseOverlayParams(width: Int, height: Int, touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun removeOverlay() {
        logShown?.let(mainHandler::removeCallbacks)
        val manager = wm ?: return
        for (v in overlayViews) {
            runCatching { manager.removeViewImmediate(v) }
        }
        overlayViews.clear()
    }
}
