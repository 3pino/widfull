package dev.widfull.plugin

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

/**
 * Registers where the fingerprint sensor under the screen is: the user taps or drags on the sensor itself, over the
 * whole panel. Never shown over the lock screen. The result is the [SensorSpot] in the extras.
 */
class SensorSpotActivity : Activity() {
    companion object {
        private const val EXTRA_X = "x"
        private const val EXTRA_Y = "y"
        private const val EXTRA_RADIUS = "radius"

        /** The radius of a spot set by a first tap, and the range it can be made (dp). */
        private const val RADIUS_DP = 42f
        private const val MIN_RADIUS_DP = 20f
        private const val MAX_RADIUS_DP = 80f
        private const val STEP_DP = 4f

        fun intent(ctx: Context, spot: SensorSpot?): Intent =
            Intent(ctx, SensorSpotActivity::class.java).also { put(it, spot) }

        private fun put(intent: Intent, spot: SensorSpot?) {
            if (spot == null) return
            intent.putExtra(EXTRA_X, spot.x).putExtra(EXTRA_Y, spot.y).putExtra(EXTRA_RADIUS, spot.radius)
        }

        fun spotOf(intent: Intent?): SensorSpot? {
            if (intent == null || !intent.hasExtra(EXTRA_X)) return null
            return SensorSpot(
                intent.getDoubleExtra(EXTRA_X, 0.0),
                intent.getDoubleExtra(EXTRA_Y, 0.0),
                intent.getDoubleExtra(EXTRA_RADIUS, 0.0),
            )
        }
    }

    /** The app's design tokens (hue 215), following the system's light and dark. */
    private class Palette(night: Boolean) {
        val bg = if (night) 0xFF081113.toInt() else 0xFFEAF8FB.toInt()
        val surface = if (night) 0xFF101A1D.toInt() else 0xFFE1EEF1.toInt()
        val border = if (night) 0xFF2A3538.toInt() else 0xFFC0CDD1.toInt()
        val text = if (night) 0xFFDDEBEE.toInt() else 0xFF131C1F.toInt()
        val accent = if (night) 0xFF07BFDE.toInt() else 0xFF00637B.toInt()
    }

    private lateinit var palette: Palette
    private var spot: SensorSpot? = null
    private lateinit var spotView: SpotView
    private lateinit var panel: LinearLayout
    private lateinit var saveButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        palette = Palette(night)
        spot = if (savedInstanceState != null) {
            spotOf(Intent().putExtras(savedInstanceState))
        } else {
            spotOf(intent)
        }
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }

        spotView = SpotView(this)
        panel = buildPanel()
        val root = FrameLayout(this).apply {
            addView(spotView, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(panel, FrameLayout.LayoutParams(dp(280f).toInt(), WRAP))
        }
        setContentView(root)
        // Over the whole panel even before the window has the focus (the bars are hidden with it)
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        root.post { placePanel() }
        update()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        spot?.let {
            outState.putDouble(EXTRA_X, it.x)
            outState.putDouble(EXTRA_Y, it.y)
            outState.putDouble(EXTRA_RADIUS, it.radius)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** The bars come back by a swipe from the edge: the whole panel is for the sensor's spot. */
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                it.hide(WindowInsets.Type.systemBars())
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN
        }
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun move(x: Float, y: Float) {
        val screen = Screen.of(this)
        val r = spot?.onScreen(screen)?.r ?: dp(RADIUS_DP).toDouble()
        spot = SensorSpot.of(Circle(x.toDouble(), y.toDouble(), r), screen)
        update()
    }

    private fun resize(change: (Double) -> Double) {
        val current = spot ?: return
        val screen = Screen.of(this)
        val circle = current.onScreen(screen)
        val r = change(circle.r).coerceIn(dp(MIN_RADIUS_DP).toDouble(), dp(MAX_RADIUS_DP).toDouble())
        spot = current.copy(radius = r / screen.naturalWidth)
        update()
    }

    private fun update() {
        spotView.invalidate()
        saveButton.isEnabled = spot != null
        saveButton.alpha = if (spot != null) 1f else 0.4f
    }

    /** The panel stays on the other half of the screen from the spot (left or right when the screen is wide). */
    private fun placePanel() {
        val screen = Screen.of(this)
        val circle = spot?.onScreen(screen)
        val wide = screen.width > screen.height
        val margin = dp(56f).toInt()
        panel.layoutParams = FrameLayout.LayoutParams(dp(280f).toInt(), WRAP).apply {
            if (wide) {
                val left = circle == null || circle.x > screen.width / 2
                gravity = Gravity.CENTER_VERTICAL or if (left) Gravity.LEFT else Gravity.RIGHT
                leftMargin = margin
                rightMargin = margin
            } else {
                val top = circle == null || circle.y > screen.height / 2
                gravity = Gravity.CENTER_HORIZONTAL or if (top) Gravity.TOP else Gravity.BOTTOM
                topMargin = margin
                bottomMargin = margin
            }
        }
    }

    private fun buildPanel(): LinearLayout {
        fun row(vararg buttons: View) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            buttons.forEach { button ->
                val params = LinearLayout.LayoutParams(0, dp(48f).toInt(), 1f)
                params.setMargins(dp(4f).toInt(), dp(4f).toInt(), dp(4f).toInt(), dp(4f).toInt())
                addView(button, params)
            }
        }

        val title = TextView(this).apply {
            text = "指紋センサーの場所をタップ"
            setTextColor(palette.text)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12f).toInt())
        }
        val smaller = button("−", palette.surface, palette.text) { resize { it - dp(STEP_DP) } }
        smaller.contentDescription = "小さく"
        val larger = button("＋", palette.surface, palette.text) { resize { it + dp(STEP_DP) } }
        larger.contentDescription = "大きく"
        val cancel = button("キャンセル", palette.surface, palette.text) { finish() }
        saveButton = button("保存", palette.accent, palette.bg) {
            val result = Intent()
            put(result, spot)
            setResult(RESULT_OK, result)
            finish()
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(row(smaller, larger), LinearLayout.LayoutParams(MATCH, WRAP))
            addView(row(cancel, saveButton), LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    private fun button(label: String, fill: Int, textColor: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(textColor)
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = dp(10f)
            setColor(fill)
            setStroke(dp(1f).toInt(), if (fill == palette.accent) fill else palette.border)
        }
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    /**
     * Draws the spot and takes the touches. A touch puts the spot under the finger; one that starts on the spot drags
     * it without a jump, so the part under the finger can be seen.
     */
    @SuppressLint("ViewConstructor")
    private inner class SpotView(context: Context) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(48, Color.red(palette.accent), Color.green(palette.accent), Color.blue(palette.accent))
        }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2f)
            color = palette.accent
        }
        private val icon = context.getDrawable(R.drawable.widfull_fingerprint)!!.mutate().apply {
            setTint(palette.accent)
        }
        private val location = IntArray(2)
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var offsetX = 0f
        private var offsetY = 0f
        private var dragging = false
        private var pinched = false
        private val pinch = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    resize { it * detector.scaleFactor }
                    return true
                }
            },
        )

        init {
            setBackgroundColor(palette.bg)
        }

        override fun onDraw(canvas: Canvas) {
            val circle = spot?.onScreen(Screen.of(context)) ?: return
            getLocationOnScreen(location)
            val x = (circle.x - location[0]).toFloat()
            val y = (circle.y - location[1]).toFloat()
            val r = circle.r.toFloat()
            canvas.drawCircle(x, y, r, fill)
            canvas.drawCircle(x, y, r, ring)
            val half = (r * 0.6f).toInt()
            icon.setBounds(x.toInt() - half, y.toInt() - half, x.toInt() + half, y.toInt() + half)
            icon.draw(canvas)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            pinch.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pinched = false
                    dragging = false
                    downX = event.rawX
                    downY = event.rawY
                    val circle = spot?.onScreen(Screen.of(context))
                    val inside = circle != null && hypot(circle.x - downX, circle.y - downY) <= circle.r
                    offsetX = if (inside) (circle!!.x - downX).toFloat() else 0f
                    offsetY = if (inside) (circle!!.y - downY).toFloat() else 0f
                    if (!inside) move(downX, downY)
                }
                MotionEvent.ACTION_POINTER_DOWN -> pinched = true
                MotionEvent.ACTION_MOVE -> {
                    if (!pinched && (dragging || hypot(event.rawX - downX, event.rawY - downY) > slop)) {
                        dragging = true
                        move(event.rawX + offsetX, event.rawY + offsetY)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    // A tap or a long press on the spot itself: there is where the sensor is
                    if (!pinched && !dragging) move(event.rawX, event.rawY)
                    placePanel()
                }
            }
            return true
        }
    }
}

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
