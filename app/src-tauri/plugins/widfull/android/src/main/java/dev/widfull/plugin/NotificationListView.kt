package dev.widfull.plugin

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.sign

/**
 * The lock screen's notifications as cards, like the system's own list: as high as the cards up to [maxHeight], then
 * scrolling. It follows the notifications by itself, so that what is open and where it is scrolled to stay.
 */
@SuppressLint("ViewConstructor")
class NotificationListView(
    context: Context,
    private val maxHeight: Int,
    private val radius: Int,
    private val isPreview: Boolean,
) : ScrollView(context) {
    /** A notification and what of it the screen shows. [content] is the app's public version when there is one. */
    private class Entry(val sbn: StatusBarNotification, val content: Notification, val hidden: Boolean)

    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    /** The group keys of the cards which are open */
    private val open = mutableSetOf<String>()
    private var touching = false
    private var stale = false
    private val changed: () -> Unit = {
        // Not under a finger: the card being flung away would be replaced
        post { if (touching) stale = true else render() }
    }

    init {
        addView(list, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        render()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        WidfullNotificationListener.addChangeListener(changed)
        render()
    }

    override fun onDetachedFromWindow() {
        WidfullNotificationListener.removeChangeListener(changed)
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST))
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        touching = ev.actionMasked != MotionEvent.ACTION_UP && ev.actionMasked != MotionEvent.ACTION_CANCEL
        val handled = super.dispatchTouchEvent(ev)
        if (!touching && stale) post { render() }
        return handled
    }

    private fun render() {
        stale = false
        list.removeAllViews()
        if (!WidfullNotificationListener.isEnabled(context)) {
            list.addView(plainCard("通知アクセスを許可すると表示されます"))
            return
        }
        val cards = cardsOf(entries(), { it.sbn.groupKey }, { it.sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 })
        cards.forEachIndexed { i, card ->
            val view = cardView(card)
            view.background = cardShape(top = i == 0, bottom = i == cards.lastIndex)
            val params = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            if (i > 0) params.topMargin = dp(2)
            list.addView(view, params)
        }
    }

    private fun entries(): List<Entry> {
        val resolver = context.contentResolver
        // On when it cannot be read is the safe side for hiding, not for showing nothing
        val show = runCatching { Settings.Secure.getInt(resolver, "lock_screen_show_notifications", 1) != 0 }.getOrDefault(true)
        val content = runCatching { Settings.Secure.getInt(resolver, "lock_screen_allow_private_notifications", 1) != 0 }
            .getOrDefault(false)
        val silent = runCatching { Settings.Secure.getInt(resolver, "lock_screen_show_silent_notifications", 1) != 0 }
            .getOrDefault(true)
        val secure = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure != false
        return WidfullNotificationListener.active().mapNotNull { active ->
            val notification = active.sbn.notification
            // The preview is on the unlocked device
            val shown = when {
                isPreview -> Shown.FULL
                active.silent && !silent -> Shown.NOT
                else -> lockScreenShown(notification.visibility, active.userVisibility, show, content, secure)
            }
            when (shown) {
                Shown.NOT -> null
                Shown.FULL -> Entry(active.sbn, notification, hidden = false)
                Shown.HIDDEN -> {
                    val public = notification.publicVersion
                    Entry(active.sbn, public ?: notification, hidden = public == null)
                }
            }
        }
    }

    private fun cardView(card: CardOf<Entry>): View {
        val first = card.children.first()
        val group = card.children.size > 1
        val key = first.sbn.groupKey
        val isOpen = key in open
        val all = card.children + listOfNotNull(card.summary)
        val clearable = all.all { it.sbn.isClearable }
        val dismiss = { WidfullNotificationListener.dismiss(all.map { it.sbn.key }) }
        val view = SwipeCard(context, if (clearable) dismiss else null)

        val messaging = if (first.hidden || group) null else messaging(first.content)
        val row = LinearLayout(context).apply {
            setPadding(dp(14), dp(12), dp(8), dp(12))
        }
        row.addView(icon(first, messaging), LinearLayout.LayoutParams(dp(36), dp(36)))

        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val time = ago(card.children.maxOf { it.sbn.postTime }, System.currentTimeMillis())
        when {
            group -> {
                body.addView(titleLine(appLabel(first.sbn.packageName), time))
                val children = if (isOpen) card.children else card.children.take(2)
                children.forEach { body.addView(childView(it, isOpen)) }
            }
            first.hidden -> {
                body.addView(titleLine(appLabel(first.sbn.packageName), time))
                body.addView(line("内容は非表示です", false))
            }
            else -> {
                val title = messaging?.title ?: title(first)
                body.addView(titleLine(title, time))
                val text = if (isOpen) messaging?.all ?: fullText(first.content) else messaging?.last ?: shortText(first.content)
                if (text.isNotBlank()) body.addView(line(text, isOpen))
            }
        }
        row.addView(body, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12) })

        if (!group && !first.hidden && messaging == null) {
            picture(first.content.getLargeIcon())?.let {
                val size = if (isOpen) 48 else 40
                val image = rounded(it, dp(10).toFloat())
                row.addView(image, LinearLayout.LayoutParams(dp(size), dp(size)).apply { marginStart = dp(8) })
            }
        }
        val toggle = {
            if (!open.remove(key)) open.add(key)
            render()
        }
        if (group || !first.hidden) {
            row.addView(chevron(if (group) card.children.size else 0, isOpen, toggle))
        }
        view.addView(row)

        if (!group && isOpen && !first.hidden) {
            actions(first)?.let(view::addView)
        }
        // A closed group opens on a tap, like the system's
        view.setOnClickListener { if (group && !isOpen) toggle() else openNotification(first.sbn) }
        return view
    }

    /** One notification of a group. Open, it has its own tap and buttons. */
    private fun childView(entry: Entry, isOpen: Boolean): View {
        val title = if (entry.hidden) "内容は非表示です" else title(entry)
        val text = if (entry.hidden) "" else shortText(entry.content)
        val line = TextView(context).apply {
            val joined = android.text.SpannableStringBuilder(title)
            joined.setSpan(android.text.style.ForegroundColorSpan(LockScreenViewBuilder.TEXT_PRIMARY), 0, joined.length, 0)
            if (text.isNotBlank()) joined.append("  ").append(text)
            this.text = joined
            setTextColor(LockScreenViewBuilder.TEXT_MUTED)
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        if (!isOpen) return line
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, 0)
            addView(line)
            if (!entry.hidden) actions(entry, inGroup = true)?.let { addView(it) }
            setOnClickListener { openNotification(entry.sbn) }
        }
    }

    private fun actions(entry: Entry, inGroup: Boolean = false): View? {
        // A public version stands in for a notification whose content and buttons are not to be shown
        if (entry.content !== entry.sbn.notification) return null
        val actions = entry.content.actions?.filter { it.actionIntent != null }.orEmpty()
        if (actions.isEmpty()) return null
        val bar = LinearLayout(context).apply {
            setPadding(if (inGroup) 0 else dp(54), 0, dp(6), dp(if (inGroup) 0 else 6))
        }
        actions.forEach { action ->
            // Its place among all of them, also those which are left out above
            val index = entry.content.actions.indexOf(action)
            val button = TextView(context).apply {
                text = action.title
                setTextColor(LockScreenViewBuilder.ACCENT_COLOR)
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(if (inGroup) 0 else dp(8), dp(8), dp(12), dp(8))
                setOnClickListener {
                    if (NotificationActions.needsUnlock(action)) {
                        unlockFor(entry.sbn, index)
                    } else {
                        NotificationActions.send(context, action.actionIntent)
                    }
                }
            }
            // The weight shrinks the buttons which do not fit side by side
            bar.addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, 1f))
        }
        return FrameLayout(context).apply { addView(bar, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)) }
    }

    private fun openNotification(sbn: StatusBarNotification) = unlockFor(sbn, -1)

    private fun unlockFor(sbn: StatusBarNotification, action: Int) {
        // The overlay would cover the unlock screen
        if (!isPreview) ActionExecutor.dismissIfConfigured(context, always = true)
        NotificationActivity.launch(context, sbn.key, sbn.packageName, action)
    }

    private class Messages(val title: String, val last: String, val all: String)

    private fun messaging(notification: Notification): Messages? {
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification) ?: return null
        val messages = style.messages.ifEmpty { return null }
        val together = style.isGroupConversation
        fun said(m: NotificationCompat.MessagingStyle.Message): String {
            val name = m.person?.name
            return if (together && name != null) "$name  ${m.text ?: ""}" else m.text?.toString().orEmpty()
        }
        val title = style.conversationTitle ?: messages.last().person?.name
            ?: notification.extras.getCharSequence(Notification.EXTRA_TITLE) ?: ""
        return Messages(title.toString(), said(messages.last()), messages.joinToString("\n", transform = ::said))
    }

    private fun title(entry: Entry): String =
        entry.content.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() }
            ?: appLabel(entry.sbn.packageName)

    private fun shortText(notification: Notification): String {
        val extras = notification.extras
        return (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.firstOrNull())?.toString().orEmpty()
    }

    private fun fullText(notification: Notification): String {
        val extras = notification.extras
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (!lines.isNullOrEmpty()) return lines.joinToString("\n")
        return extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: shortText(notification)
    }

    private fun appLabel(packageName: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(packageName)

    private fun titleLine(title: String, time: String): View {
        val row = LinearLayout(context).apply { gravity = Gravity.BOTTOM }
        val name = TextView(context).apply {
            text = title
            setTextColor(LockScreenViewBuilder.TEXT_PRIMARY)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val at = TextView(context).apply {
            text = "・$time"
            setTextColor(LockScreenViewBuilder.TEXT_MUTED)
            textSize = 12f
        }
        // The weight shrinks a long title instead of pushing the time out
        row.addView(name, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, 1f))
        row.addView(at, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(4) })
        return FrameLayout(context).apply { addView(row, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)) }
    }

    private fun line(value: String, whole: Boolean) = TextView(context).apply {
        text = value
        setTextColor(LockScreenViewBuilder.TEXT_MUTED)
        textSize = 13f
        if (!whole) {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    /** The app's small icon in its color, or the sender's picture with the small icon on it. */
    private fun icon(entry: Entry, messaging: Messages?): View {
        val notification = entry.content
        val color = if (notification.color == Notification.COLOR_DEFAULT) {
            LockScreenViewBuilder.ACCENT_COLOR
        } else {
            notification.color or Color.BLACK
        }
        val glyph = if (ColorUtils.calculateLuminance(color) < 0.4) Color.WHITE else Color.rgb(13, 16, 22)
        val small = runCatching { notification.smallIcon?.loadDrawable(context)?.mutate()?.apply { setTint(glyph) } }
            .getOrNull()
        fun circle(pad: Int) = ImageView(context).apply {
            setImageDrawable(small)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
            setPadding(pad, pad, pad, pad)
        }
        val sender = if (messaging == null) null else picture(notification.getLargeIcon())
        if (sender == null) return circle(dp(8))
        return FrameLayout(context).apply {
            clipChildren = false
            addView(rounded(sender, dp(18).toFloat()), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(circle(dp(3)), FrameLayout.LayoutParams(dp(16), dp(16), Gravity.BOTTOM or Gravity.END))
        }
    }

    private fun picture(icon: Icon?): Drawable? = runCatching { icon?.loadDrawable(context) }.getOrNull()

    private fun rounded(picture: Drawable, corner: Float) = ImageView(context).apply {
        setImageDrawable(picture)
        scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, corner)
            }
        }
        clipToOutline = true
    }

    private fun chevron(count: Int, up: Boolean, toggle: () -> Unit): View {
        val pill = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(28)
            setPadding(dp(6), 0, dp(6), 0)
            background = GradientDrawable().apply {
                cornerRadius = dp(11).toFloat()
                setColor(LockScreenViewBuilder.BG_SURFACE_ALT)
            }
        }
        if (count > 0) {
            val number = TextView(context).apply {
                text = count.toString()
                setTextColor(LockScreenViewBuilder.TEXT_PRIMARY)
                textSize = 12f
            }
            pill.addView(number)
        }
        pill.addView(Chevron(context, up), LinearLayout.LayoutParams(dp(14), dp(14)))
        // The space around the mark takes the touch too
        return FrameLayout(context).apply {
            setPadding(dp(6), 0, dp(6), dp(12))
            addView(pill, FrameLayout.LayoutParams(WRAP_CONTENT, dp(22)))
            contentDescription = if (up) "閉じる" else "開く"
            setOnClickListener { toggle() }
        }
    }

    private fun plainCard(message: String): View = TextView(context).apply {
        text = message
        setTextColor(LockScreenViewBuilder.TEXT_MUTED)
        textSize = 13f
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = cardShape(top = true, bottom = true)
    }

    /** The list's outer corners are the layout's; between cards they are small. */
    private fun cardShape(top: Boolean, bottom: Boolean) = GradientDrawable().apply {
        val inner = minOf(radius, dp(4)).toFloat()
        val up = if (top) radius.toFloat() else inner
        val down = if (bottom) radius.toFloat() else inner
        cornerRadii = floatArrayOf(up, up, up, up, down, down, down, down)
        setColor(LockScreenViewBuilder.BG_SURFACE)
    }

    private fun dp(value: Int) = LockScreenViewBuilder.dp(context, value)
}

/** A card which is flung away sideways. Without [dismiss] it follows a little and comes back. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
private class SwipeCard(context: Context, private val dismiss: (() -> Unit)?) : LinearLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var swiping = false
    /** The finger went up or down, which is not a tap */
    private var strayed = false

    init {
        orientation = VERTICAL
    }

    // The screen's coordinates: the card itself moves with the finger
    private fun start(ev: MotionEvent) {
        x0 = ev.rawX
        y0 = ev.rawY
        swiping = false
        strayed = false
    }

    private fun follow(ev: MotionEvent) {
        if (swiping || strayed) return
        val dx = abs(ev.rawX - x0)
        val dy = abs(ev.rawY - y0)
        if (dx <= slop && dy <= slop) return
        if (dx > dy) {
            swiping = true
            parent.requestDisallowInterceptTouchEvent(true)
            isPressed = false
        } else {
            strayed = true
            isPressed = false
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> start(ev)
            MotionEvent.ACTION_MOVE -> follow(ev)
        }
        return swiping
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val dx = ev.rawX - x0
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> start(ev)
            MotionEvent.ACTION_MOVE -> {
                follow(ev)
                if (swiping) {
                    translationX = if (dismiss == null) dx * 0.2f else dx
                    if (dismiss != null) alpha = (1 - abs(dx) / width).coerceAtLeast(0.3f)
                }
                if (swiping || strayed) return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (swiping) {
                    val away = dismiss.takeIf { ev.actionMasked == MotionEvent.ACTION_UP && abs(dx) > width / 3 }
                    if (away == null) {
                        animate().translationX(0f).alpha(1f)
                    } else {
                        animate().translationX(sign(dx) * width * 1.2f).alpha(0f).setDuration(180).withEndAction(away)
                    }
                    swiping = false
                    return true
                }
                if (strayed) return true
            }
        }
        return super.onTouchEvent(ev)
    }
}

private class Chevron(context: Context, private val up: Boolean) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = LockScreenViewBuilder.dp(context, 2).toFloat()
        color = LockScreenViewBuilder.TEXT_PRIMARY
    }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val ends = if (up) 0.62f else 0.38f
        val point = if (up) 0.38f else 0.62f
        path.reset()
        path.moveTo(w * 0.22f, h * ends)
        path.lineTo(w * 0.5f, h * point)
        path.lineTo(w * 0.78f, h * ends)
        canvas.drawPath(path, paint)
    }
}
