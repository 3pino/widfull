package dev.widfull.plugin

import android.view.View
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The lines of the diagnostic log which tell, from a device this app cannot be tried on, why a touch on the
 * fingerprint sensor did not unlock it: where the windows are, and whether a touch stayed in one of them.
 */
internal object LockScreenLog {
    /** A window of the lock screen, as it is on the screen. */
    data class Placed(val kind: String, val touchable: Boolean, val left: Int, val top: Int, val width: Int, val height: Int)

    fun placed(kind: String, touchable: Boolean, view: View): Placed {
        val at = IntArray(2)
        view.getLocationOnScreen(at)
        return Placed(kind, touchable, at[0], at[1], view.width, view.height)
    }

    /** The screen, the sensor's spot on it, and every window over the spot. */
    fun shown(screen: Screen, sensor: Circle?, registered: Boolean, windows: List<Placed>): String {
        val spot = sensor?.let { "${it.x.roundToInt()},${it.y.roundToInt()} r=${it.r.roundToInt()}" } ?: "none"
        val over = sensor?.let { c -> windows.filter { c.touches(it.left, it.top, it.width, it.height) } }.orEmpty()
        val list = over.joinToString(";") {
            "${it.kind} ${if (it.touchable) "takes" else "passes"} ${it.left},${it.top} ${it.width}x${it.height}"
        }
        return "shown screen=${screen.width}x${screen.height} rotation=${screen.rotation} sensor=$spot " +
            "registered=$registered windows=${windows.size} taking_over_sensor=${over.count { it.touchable }} " +
            "over_sensor=[$list]"
    }

    /** A touch which a window of the lock screen took. */
    fun taken(kind: String, x: Float, y: Float, sensor: Circle?): String {
        val from = sensor?.let { " from_sensor=${hypot(x - it.x, y - it.y).roundToInt()} r=${it.r.roundToInt()}" }
        return "touch taken by $kind at=${x.roundToInt()},${y.roundToInt()}${from.orEmpty()}"
    }
}
