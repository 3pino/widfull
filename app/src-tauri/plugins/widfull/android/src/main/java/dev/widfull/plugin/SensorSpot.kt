package dev.widfull.plugin

import android.content.Context
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import kotlin.math.roundToInt

/** The whole panel in its natural orientation (pixels), and how it is turned now (`Surface.ROTATION_*`). */
data class Screen(val naturalWidth: Int, val naturalHeight: Int, val rotation: Int) {
    private val sideways get() = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
    val width get() = if (sideways) naturalHeight else naturalWidth
    val height get() = if (sideways) naturalWidth else naturalHeight

    companion object {
        fun of(ctx: Context): Screen {
            val display = ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val metrics = DisplayMetrics()
            // The whole panel, with the system bars and the cutout: the app's own metrics leave them out
            @Suppress("DEPRECATION")
            display.getRealMetrics(metrics)
            val rotation = display.rotation
            val sideways = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
            return if (sideways) {
                Screen(metrics.heightPixels, metrics.widthPixels, rotation)
            } else {
                Screen(metrics.widthPixels, metrics.heightPixels, rotation)
            }
        }
    }
}

/** A circle on the screen as it is turned now, in pixels. */
data class Circle(val x: Double, val y: Double, val r: Double) {
    fun touches(left: Int, top: Int, width: Int, height: Int): Boolean =
        left < x + r && left + width > x - r && top < y + r && top + height > y - r
}

/**
 * Where this device's fingerprint sensor under the screen is, as fractions of the whole panel in its natural
 * orientation, so that it stays at the same place when the screen turns, its resolution or display size changes, or a
 * navigation bar comes or goes. [radius] is a fraction of the natural width.
 */
data class SensorSpot(val x: Double, val y: Double, val radius: Double) {
    fun onScreen(screen: Screen): Circle {
        val w = screen.naturalWidth.toDouble()
        val h = screen.naturalHeight.toDouble()
        val nx = x * w
        val ny = y * h
        val r = radius * w
        return when (screen.rotation) {
            Surface.ROTATION_90 -> Circle(ny, w - nx, r)
            Surface.ROTATION_180 -> Circle(w - nx, h - ny, r)
            Surface.ROTATION_270 -> Circle(h - ny, nx, r)
            else -> Circle(nx, ny, r)
        }
    }

    /** The percentages older versions read: an app of those goes on using this spot, roughly. */
    val xPct get() = (x * 100).roundToInt()
    val yPct get() = (y * 100).roundToInt()

    companion object {
        /** The reverse of [onScreen]. */
        fun of(circle: Circle, screen: Screen): SensorSpot {
            val w = screen.naturalWidth.toDouble()
            val h = screen.naturalHeight.toDouble()
            val (nx, ny) = when (screen.rotation) {
                Surface.ROTATION_90 -> w - circle.y to circle.x
                Surface.ROTATION_180 -> w - circle.x to h - circle.y
                Surface.ROTATION_270 -> circle.y to h - circle.x
                else -> circle.x to circle.y
            }
            return SensorSpot((nx / w).coerceIn(0.0, 1.0), (ny / h).coerceIn(0.0, 1.0), circle.r / w)
        }

        /**
         * The circle versions up to 0.0.5 kept clear: percentages of the app's own display area ([appWidth] ×
         * [appHeight], which may leave the navigation bar out) and a radius in dp.
         */
        fun legacyCircle(cutout: UdfpsCutout, appWidth: Int, appHeight: Int, density: Float): Circle = Circle(
            (appWidth * cutout.xPct / 100).toDouble(),
            (appHeight * cutout.yPct / 100).toDouble(),
            (cutout.radiusDp * density).toInt().toDouble(),
        )
    }
}

/** Where the sensor is on the screen now: the registered spot, or else what an older version meant. */
fun UdfpsCutout.circle(ctx: Context): Circle = sensor?.onScreen(Screen.of(ctx))
    ?: ctx.resources.displayMetrics.let { SensorSpot.legacyCircle(this, it.widthPixels, it.heightPixels, it.density) }
