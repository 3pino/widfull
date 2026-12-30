package dev.widfull.plugin

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Region
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout

/**
 * Leaves [hole] (screen coordinates) out of what a window of the lock screen draws: an optical sensor lights the finger
 * through the screen, and the system's fingerprint mark is under it.
 */
private fun View.clipOut(canvas: Canvas, hole: Circle, location: IntArray, path: Path) {
    getLocationOnScreen(location)
    path.reset()
    path.addCircle(
        (hole.x - location[0]).toFloat(),
        (hole.y - location[1]).toFloat(),
        hole.r.toFloat(),
        Path.Direction.CW,
    )
    if (Build.VERSION.SDK_INT >= 26) {
        canvas.clipOutPath(path)
    } else {
        @Suppress("DEPRECATION")
        canvas.clipPath(path, Region.Op.DIFFERENCE)
    }
}

/** The lock screen's dimmed backdrop. */
@SuppressLint("ViewConstructor")
class BackdropView(context: Context, private val color: Int, private val hole: Circle?) : View(context) {
    private val location = IntArray(2)
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        hole?.let { clipOut(canvas, it, location, path) }
        canvas.drawColor(color)
        canvas.restore()
    }
}

/** The window of one item: draws it with [hole] left out, and tells where a touch it takes began. */
@SuppressLint("ViewConstructor")
class ItemFrame(context: Context, private val hole: Circle?, private val onDown: (MotionEvent) -> Unit) :
    FrameLayout(context) {
    private val location = IntArray(2)
    private val path = Path()

    override fun dispatchDraw(canvas: Canvas) {
        canvas.save()
        hole?.let { clipOut(canvas, it, location, path) }
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) onDown(event)
        return super.dispatchTouchEvent(event)
    }
}
