package dev.widfull.plugin

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

object LockScreenViewBuilder {
    // Solid opaque surfaces aligned with @3pino/design-system (hue 215 dark theme).
    val BG_SURFACE = Color.rgb(28, 33, 42)
    val BG_SURFACE_ALT = Color.rgb(38, 45, 57)
    val BORDER_COLOR = Color.rgb(58, 67, 82)
    val TEXT_PRIMARY = Color.rgb(236, 240, 246)
    val TEXT_MUTED = Color.rgb(160, 171, 189)
    val ACCENT_COLOR = Color.rgb(112, 169, 255)

    fun dp(ctx: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            ctx.resources.displayMetrics,
        ).toInt()
    }

    fun buildFullContainer(
        ctx: Context,
        config: WidfullConfig,
        isPreview: Boolean = false,
        onClosePreview: (() -> Unit)? = null,
    ): FrameLayout {
        val dm = ctx.resources.displayMetrics
        val root = FrameLayout(ctx).apply {
            val alpha = (config.backgroundDim * 255 / 100).coerceIn(0, 255)
            setBackgroundColor(Color.argb(alpha, 10, 12, 16))
        }

        val radius = dp(ctx, config.lockscreen.cornerRadius)
        for (item in config.lockscreen.items) {
            val at = config.lockscreen.place(item, dm.widthPixels, dm.heightPixels, dm.density)
            val view = buildItemView(ctx, item, at.width, at.height, radius, isPreview = isPreview)
            val height = if (item.wrapsContent) ViewGroup.LayoutParams.WRAP_CONTENT else at.height
            val lp = FrameLayout.LayoutParams(at.width, height).apply {
                leftMargin = at.x
                topMargin = at.y
            }
            root.addView(view, lp)
        }

        if (onClosePreview != null) {
            val closeBtn = TextView(ctx).apply {
                text = "プレビューを閉じる"
                setTextColor(TEXT_PRIMARY)
                textSize = 13f
                setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8))
                background = solidCard(BG_SURFACE_ALT, BORDER_COLOR, dp(ctx, 20))
                setOnClickListener { onClosePreview() }
            }
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END,
            ).apply {
                topMargin = dp(ctx, 18)
                rightMargin = dp(ctx, 16)
            }
            root.addView(closeBtn, lp)
        }

        return root
    }

    fun buildItemView(
        ctx: Context,
        item: LockItem,
        widthPx: Int,
        heightPx: Int,
        radiusPx: Int,
        isPreview: Boolean = false,
    ): View {
        // The list has no card of its own, and is only as high as its cards
        if (item.kind == "notifications") return NotificationListView(ctx, heightPx, radiusPx, isPreview)

        val density = ctx.resources.displayMetrics.density.coerceAtLeast(1f)
        val widthDp = (widthPx / density).toInt()
        val heightDp = (heightPx / density).toInt()

        if (item.kind == "music") return MusicView(ctx, widthPx, heightPx, radiusPx, item.artwork, isPreview)

        if (item.kind == "app_widget" && item.appWidgetId > 0) {
            val hostView = WidgetHostBridge.createView(ctx, item.appWidgetId, widthDp, heightDp)
            if (hostView != null) {
                val frame = object : FrameLayout(ctx) {
                    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                        val handled = super.dispatchTouchEvent(ev)
                        if (!isPreview && ev.actionMasked == MotionEvent.ACTION_UP) {
                            post { ActionExecutor.dismissIfConfigured(ctx, always = false) }
                        }
                        return handled
                    }
                }
                frame.background = solidCard(BG_SURFACE, BORDER_COLOR, radiusPx)
                frame.addView(
                    hostView,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                )
                return frame
            }
        }

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val pad = dp(ctx, 10)
            setPadding(pad, pad, pad, pad)
            if (item.kind != "clock" && item.kind != "fingerprint") {
                val fill = if (item.kind == "dismiss") BG_SURFACE_ALT else BG_SURFACE
                background = solidCard(fill, BORDER_COLOR, radiusPx)
            }
        }

        when (item.kind) {
            "clock" -> {
                val timeClock = TextClock(ctx).apply {
                    // TextClock takes the one which Android's setting asks for, and follows its changes
                    format12Hour = if (item.hourCycle == "24h") "HH:mm" else "h:mm"
                    format24Hour = if (item.hourCycle == "12h") "h:mm" else "HH:mm"
                    setTextColor(TEXT_PRIMARY)
                    textSize = 46f
                    typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
                    gravity = Gravity.CENTER
                }
                val dateClock = TextClock(ctx).apply {
                    format24Hour = "M月d日 (E)"
                    format12Hour = "M月d日 (E)"
                    setTextColor(TEXT_MUTED)
                    textSize = 15f
                    gravity = Gravity.CENTER
                }
                container.addView(timeClock)
                container.addView(dateClock)
            }

            "fingerprint" -> {
                val icon = TextView(ctx).apply {
                    text = "◎"
                    setTextColor(ACCENT_COLOR)
                    textSize = 26f
                    gravity = Gravity.CENTER
                }
                val sub = TextView(ctx).apply {
                    text = item.label.ifBlank { "指紋で解除" }
                    setTextColor(TEXT_MUTED)
                    textSize = 11f
                    gravity = Gravity.CENTER
                }
                container.addView(icon)
                container.addView(sub)
            }

            "dismiss" -> {
                val title = TextView(ctx).apply {
                    text = item.label.ifBlank { "閉じる" }
                    setTextColor(TEXT_PRIMARY)
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                val sub = TextView(ctx).apply {
                    text = "通常のロック画面へ"
                    setTextColor(TEXT_MUTED)
                    textSize = 11f
                    gravity = Gravity.CENTER
                }
                container.addView(title)
                container.addView(sub)
            }

            else -> {
                val title = TextView(ctx).apply {
                    text = item.label
                    setTextColor(TEXT_PRIMARY)
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                }
                container.addView(title)
                if (item.kind == "app_widget" && item.appWidgetId <= 0) {
                    val badge = TextView(ctx).apply {
                        text = "ウィジェット未選択"
                        setTextColor(ACCENT_COLOR)
                        textSize = 10f
                        gravity = Gravity.CENTER
                    }
                    container.addView(badge)
                }
            }
        }

        if (item.kind != "clock") {
            container.setOnClickListener {
                ActionExecutor.handleLockItemTap(ctx, item, isPreview = isPreview)
            }
        }
        return container
    }

    fun solidCard(fillColor: Int, strokeColor: Int, radiusPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(fillColor)
            setStroke(2, strokeColor)
        }
    }
}
