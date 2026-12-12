package dev.fullwid.plugin

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class FullwidAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        private var instance: FullwidAccessibilityService? = null

        fun isRunning(): Boolean = instance != null

        fun isEnabledInSettings(ctx: Context): Boolean {
            val enabled = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val target = ComponentName(ctx, FullwidAccessibilityService::class.java).flattenToString()
            return enabled.split(':').any { it.equals(target, ignoreCase = true) }
        }

        fun performGlobal(action: Int): Boolean {
            return instance?.performGlobalAction(action) ?: false
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val overlayViews = mutableListOf<View>()
    private var wm: WindowManager? = null

    private val configListener: (FullwidConfig) -> Unit = {
        mainHandler.post { syncLockScreenState() }
    }

    private val notifListener: () -> Unit = {
        mainHandler.post {
            if (overlayViews.isNotEmpty()) syncLockScreenState()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_SCREEN_OFF -> syncLockScreenState()
                Intent.ACTION_USER_PRESENT -> removeOverlay()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ConfigStore.addListener(configListener)
        FullwidNotificationListener.addChangeListener(notifListener)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
        syncLockScreenState()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // State is driven by screen/keyguard broadcasts and config listeners.
    }

    override fun onInterrupt() {
        removeOverlay()
    }

    override fun onDestroy() {
        ConfigStore.removeListener(configListener)
        FullwidNotificationListener.removeChangeListener(notifListener)
        runCatching { unregisterReceiver(screenReceiver) }
        removeOverlay()
        WidgetHostBridge.stopListening(this)
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun isLocked(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isKeyguardLocked
    }

    private fun syncLockScreenState() {
        val cfg = ConfigStore.load(this)
        if (!cfg.enabled || !isLocked()) {
            removeOverlay()
            return
        }
        if (cfg.overlayMode == "activity") {
            removeOverlay()
            LockScreenActivity.launchLockScreen(this)
            return
        }
        showOverlay(cfg)
    }

    private fun showOverlay(cfg: FullwidConfig) {
        val manager = wm ?: return
        removeOverlay()

        val dm = resources.displayMetrics
        val widthPx = dm.widthPixels
        val heightPx = dm.heightPixels

        // 1) Non-touchable backdrop so hardware UDFPS and system gestures underneath always receive touches.
        val backdrop = View(this).apply {
            val alpha = (cfg.backgroundDim * 255 / 100).coerceIn(0, 245)
            setBackgroundColor(Color.argb(alpha, 8, 12, 20))
        }
        val backdropParams = baseOverlayParams(
            width = WindowManager.LayoutParams.MATCH_PARENT,
            height = WindowManager.LayoutParams.MATCH_PARENT,
            touchable = false,
        )
        if (runCatching { manager.addView(backdrop, backdropParams) }.isSuccess) {
            overlayViews.add(backdrop)
        }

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

            val touchesUdfps = cfg.udfpsCutout.enabled &&
                overlapsUdfps(x, y, itemW, itemH, widthPx, heightPx, cfg.udfpsCutout)
            val touchable = item.kind != "clock" &&
                item.kind != "notifications" &&
                !(item.kind == "fingerprint" && cfg.udfpsCutout.enabled) &&
                !touchesUdfps

            val view = LockScreenViewBuilder.buildItemView(this, item, itemW, itemH)
            val params = baseOverlayParams(itemW, itemH, touchable).apply {
                gravity = Gravity.TOP or Gravity.START
                this.x = x
                this.y = y
            }
            if (runCatching { manager.addView(view, params) }.isSuccess) {
                overlayViews.add(view)
            }
        }
    }

    private fun overlapsUdfps(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        screenW: Int,
        screenH: Int,
        cutout: UdfpsCutout,
    ): Boolean {
        val cx = screenW * cutout.xPct / 100
        val cy = screenH * cutout.yPct / 100
        val r = LockScreenViewBuilder.dp(this, cutout.radiusDp)
        return x < cx + r && x + w > cx - r && y < cy + r && y + h > cy - r
    }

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
        val manager = wm ?: return
        for (v in overlayViews) {
            runCatching { manager.removeViewImmediate(v) }
        }
        overlayViews.clear()
    }
}
