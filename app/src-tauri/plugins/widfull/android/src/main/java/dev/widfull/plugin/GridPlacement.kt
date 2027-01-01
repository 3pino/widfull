package dev.widfull.plugin

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Where an item is on the screen, in pixels. */
data class Placement(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * The larger part above or below [circle], for a view which takes touches all over and so must not cover the sensor.
 * Itself when the circle is not on it, or nothing would be left.
 */
fun Placement.without(circle: Circle): Placement {
    if (!circle.touches(x, y, width, height)) return this
    val above = floor(circle.y - circle.r).toInt() - y
    val under = ceil(circle.y + circle.r).toInt()
    val below = y + height - under
    return when {
        above >= below && above > 0 -> copy(height = above)
        below > 0 -> copy(y = under, height = below)
        else -> this
    }
}

/**
 * The item's cells on a screen of this size. The two edges are rounded rather than the size, so that items with no gap
 * between them meet without a seam.
 */
fun SurfaceLayout.place(item: LockItem, screenWidth: Int, screenHeight: Int, density: Float): Placement {
    val between = gap * density
    val side = paddingSide * density
    val top = paddingTop * density
    val cellWidth = (screenWidth - 2 * side - (columns - 1) * between) / columns
    val cellHeight = (screenHeight - top - paddingBottom * density - (rows - 1) * between) / rows
    val left = side + item.col * (cellWidth + between)
    val upper = top + item.row * (cellHeight + between)
    val x = left.roundToInt()
    val y = upper.roundToInt()
    val right = (left + item.colSpan * cellWidth + (item.colSpan - 1) * between).roundToInt()
    val bottom = (upper + item.rowSpan * cellHeight + (item.rowSpan - 1) * between).roundToInt()
    // A window needs a size, also when lengths set on a larger screen leave none
    return Placement(x, y, (right - x).coerceAtLeast(1), (bottom - y).coerceAtLeast(1))
}
