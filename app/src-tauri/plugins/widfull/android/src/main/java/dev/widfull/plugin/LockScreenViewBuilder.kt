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
    private val BG_SURFACE = Color.rgb(28, 33, 42)
    private val BG_SURFACE_ALT = Color.rgb(38, 45, 57)
    private val BORDER_COLOR = Color.rgb(58, 67, 82)
    private val TEXT_PRIMARY = Color.rgb(236, 240, 246)
    private val TEXT_MUTED = Color.rgb(160, 171, 189)
    private val ACCENT_COLOR = Color.rgb(112, 169, 255)

    fun dp(ctx: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            ctx.resources.displayMetrics,
        ).toInt()
    }

    /** Builds a full-screen preview / activity view containing all configured lockscreen items. */
    fun buildFullContainer(
        ctx: Context,
        config: WidfullConfig,
        isPreview: Boolean = false,
        onClosePreview: (() -> Unit)? = null,
    ): FrameLayout {
        val dm = ctx.resources.displayMetrics
        val widthPx = dm.widthPixels
        val heightPx = dm.heightPixels
        val root = FrameLayout(ctx).apply {
            val alpha = (config.backgroundDim * 255 / 100).coerceIn(0, 255)
            setBackgroundColor(Color.argb(alpha, 10, 12, 16))
        }

        val padH = dp(ctx, 16)
        val padTop = dp(ctx, 48)
        val padBottom = dp(ctx, 36)
        val gridW = (widthPx - padH * 2).coerceAtLeast(100)
        val gridH = (heightPx - padTop - padBottom).coerceAtLeast(200)
        val cols = config.lockscreen.columns.coerceAtLeast(1)
        val rows = config.lockscreen.rows.coerceAtLeast(1)
        val cellW = gridW / cols
        val cellH = gridH / rows
        val gap = dp(ctx, 8)

        for (item in config.lockscreen.items) {
            val itemW = (cellW * item.colSpan - gap).coerceAtLeast(dp(ctx, 40))
            val itemH = (cellH * item.rowSpan - gap).coerceAtLeast(dp(ctx, 40))
            val left = padH + cellW * item.col + gap / 2
            val top = padTop + cellH * item.row + gap / 2
            val view = buildItemView(ctx, item, itemW, itemH, isPreview = isPreview)
            val lp = FrameLayout.LayoutParams(itemW, itemH).apply {
                leftMargin = left
                topMargin = top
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
        isPreview: Boolean = false,
    ): View {
        val density = ctx.resources.displayMetrics.density.coerceAtLeast(1f)
        val widthDp = (widthPx / density).toInt()
        val heightDp = (heightPx / density).toInt()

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
                frame.background = solidCard(BG_SURFACE, BORDER_COLOR, dp(ctx, 14))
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
                background = solidCard(fill, BORDER_COLOR, dp(ctx, 14))
            }
        }

        when (item.kind) {
            "clock" -> {
                val timeClock = TextClock(ctx).apply {
                    format24Hour = if (item.clockFormat == "12h") "hh:mm" else "HH:mm"
                    format12Hour = "hh:mm"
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

            "notifications" -> {
                container.gravity = Gravity.TOP or Gravity.START
                val header = TextView(ctx).apply {
                    text = item.label.ifBlank { "通知" }
                    setTextColor(TEXT_MUTED)
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                }
                container.addView(header)
                val notifs = WidfullNotificationListener.currentNotifications(ctx, item.maxNotifications)
                if (notifs.isEmpty()) {
                    val empty = TextView(ctx).apply {
                        text = if (WidfullNotificationListener.isEnabled(ctx)) {
                            "通知はありません"
                        } else {
                            "通知アクセスを許可すると表示されます"
                        }
                        setTextColor(TEXT_MUTED)
                        textSize = 13f
                        setPadding(0, dp(ctx, 6), 0, 0)
                    }
                    container.addView(empty)
                } else {
                    for (n in notifs) {
                        val row = TextView(ctx).apply {
                            text = if (n.text.isNotBlank()) "${n.title}: ${n.text}" else n.title
                            setTextColor(TEXT_PRIMARY)
                            textSize = 13f
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            setPadding(0, dp(ctx, 5), 0, 0)
                        }
                        container.addView(row)
                    }
                }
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
                val badge = TextView(ctx).apply {
                    text = when {
                        item.kind == "app_widget" && item.appWidgetId <= 0 -> "ウィジェット未選択"
                        item.unlockRequired -> "解除して起動"
                        else -> "ロック画面で実行"
                    }
                    setTextColor(ACCENT_COLOR)
                    textSize = 10f
                    gravity = Gravity.CENTER
                }
                container.addView(title)
                container.addView(badge)
            }
        }

        if (item.kind != "clock" && item.kind != "notifications") {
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
