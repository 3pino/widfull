package dev.widfull.plugin

import android.content.Context
import android.content.res.Resources
import android.hardware.display.DisplayManager
import android.view.Display
import dev.threepino.shizuku.ShizukuShell

/** What the device itself says about where its fingerprint sensor under the screen is. */
object SensorLocator {
    /** What SystemUI's dump says: the sensor's box (left, top, right, bottom), that there is none, or nothing. */
    sealed class Dump {
        data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) : Dump()
        data object NoSensor : Dump()
        data object Unknown : Dump()
    }

    /** AOSP's `AuthController` dump: `udfpsBounds` is in the natural orientation at the current resolution. */
    fun parseDump(text: String): Dump {
        val match = Regex("""udfpsBounds=(?:Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\)|(null))""", RegexOption.IGNORE_CASE)
            .find(text) ?: return Dump.Unknown
        if (match.groupValues[5].isNotEmpty()) {
            // It is also null before the sensors are registered, so null means no sensor only after that
            return if (text.contains("allFingerprintAuthenticatorsRegistered=true")) Dump.NoSensor else Dump.Unknown
        }
        val (left, top, right, bottom) = (1..4).map { match.groupValues[it].toInt() }
        return if (right > left && bottom > top) Dump.Box(left, top, right, bottom) else Dump.Unknown
    }

    /** A spot from a circle in pixels of a panel `width` × `height`; null when it is not on the panel. */
    fun spot(x: Double, y: Double, r: Double, width: Int, height: Int): SensorSpot? {
        if (width <= 0 || height <= 0 || r <= 0 || r > width / 2.0) return null
        if (x <= 0 || x >= width || y <= 0 || y >= height) return null
        return SensorSpot(x / width, y / height, r / width)
    }

    /**
     * Xiaomi's properties: the sensor's top left corner `x,y` and its size `width,height`, in the panel's own pixels.
     */
    fun parseXiaomi(location: String, size: String, width: Int, height: Int): SensorSpot? {
        fun pair(text: String) = text.trim().split(',').mapNotNull { it.trim().toIntOrNull() }.takeIf { it.size == 2 }
        val (x, y) = pair(location) ?: return null
        val (w, h) = pair(size) ?: return null
        return spot(x + w / 2.0, y + h / 2.0, w / 2.0, width, height)
    }

    /** Runs shell commands through Shizuku: call off the main thread. */
    fun locate(ctx: Context): SensorSpot? {
        val shell = ShizukuShell.state(ctx) == ShizukuShell.State.READY
        if (shell) {
            val result = ShizukuShell.exec(
                listOf("dumpsys", "activity", "service", "com.android.systemui/.SystemUIService", "AuthController"),
                10,
            )
            when (val dump = parseDump(result.output)) {
                is Dump.Box -> {
                    val screen = Screen.of(ctx)
                    return spot(
                        (dump.left + dump.right) / 2.0,
                        (dump.top + dump.bottom) / 2.0,
                        maxOf(dump.right - dump.left, dump.bottom - dump.top) / 2.0,
                        screen.naturalWidth,
                        screen.naturalHeight,
                    )
                }
                // A sensor on the side or the back: the other sources would be left over from another model
                Dump.NoSensor -> return null
                Dump.Unknown -> Unit
            }
        }

        // The next two are in the pixels of the panel's highest resolution
        val mode = ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            .supportedModes.maxByOrNull { it.physicalWidth.toLong() * it.physicalHeight } ?: return null
        val width = mode.physicalWidth
        val height = mode.physicalHeight

        frameworkProps()?.let { (x, y, r) -> spot(x.toDouble(), y.toDouble(), r.toDouble(), width, height) }
            ?.let { return it }

        if (!shell) return null
        fun prop(name: String) = ShizukuShell.exec(listOf("getprop", name), 5).output
        return parseXiaomi(
            prop("persist.vendor.sys.fp.fod.location.X_Y"),
            prop("persist.vendor.sys.fp.fod.size.width_height"),
            width,
            height,
        )
    }

    /** The framework's `config_udfps_sensor_props` (x, y, radius), which some devices fill in. */
    private fun frameworkProps(): Triple<Int, Int, Int>? = runCatching {
        val res = Resources.getSystem()
        val id = res.getIdentifier("config_udfps_sensor_props", "array", "android")
        val values = if (id == 0) IntArray(0) else res.getIntArray(id)
        if (values.size >= 3) Triple(values[0], values[1], values[2]) else null
    }.getOrNull()
}
