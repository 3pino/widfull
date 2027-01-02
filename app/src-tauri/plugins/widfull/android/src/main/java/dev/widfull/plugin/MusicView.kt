package dev.widfull.plugin

import android.annotation.SuppressLint
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * What is playing and the buttons which control it, as high as its item at [heightPx]. Of no height while nothing plays,
 * so that touches there go through. It follows the players by itself, which are read with the access to the
 * notifications, as the system's media controls are.
 *
 * [artwork] is where the picture goes, "small", "background" or "none". What does not fit into the item is left out.
 */
@SuppressLint("ViewConstructor")
class MusicView(
    context: Context,
    widthPx: Int,
    private val heightPx: Int,
    private val radius: Int,
    private val artwork: String,
    private val isPreview: Boolean,
) : FrameLayout(context) {
    private val widthDp = (widthPx / resources.displayMetrics.density).toInt()
    private val heightDp = (heightPx / resources.displayMetrics.density).toInt()

    private class Track(val title: String, val artist: String, val picture: Drawable?)

    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val access = ComponentName(context, WidfullNotificationListener::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var players = emptyList<MediaController>()
    private var listening = false
    /** Counts the changes of the players and of what they say they play */
    private var changes = 0
    /** What the views show, not to make them again under a finger when nothing of it changed */
    private var drawn: List<Any?>? = null

    private val playerChanged = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = render()

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            changes++
            render()
        }

        override fun onSessionDestroyed() = follow()
    }
    private val playersChanged = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    // The access may have been given after this was made
    private val notificationsChanged: () -> Unit = { post { if (listening) render() else listen() } }

    init {
        outlineProvider = roundedOutline(radius.toFloat())
        clipToOutline = true
        follow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        WidfullNotificationListener.addChangeListener(notificationsChanged)
        listen()
    }

    override fun onDetachedFromWindow() {
        WidfullNotificationListener.removeChangeListener(notificationsChanged)
        if (listening) manager.removeOnActiveSessionsChangedListener(playersChanged)
        listening = false
        players.forEach { it.unregisterCallback(playerChanged) }
        super.onDetachedFromWindow()
    }

    private fun listen() {
        // Refused without the access
        listening = runCatching { manager.addOnActiveSessionsChangedListener(playersChanged, access, main) }.isSuccess
        follow()
    }

    private fun follow(found: List<MediaController>? = null) {
        players.forEach { it.unregisterCallback(playerChanged) }
        players = found ?: runCatching { manager.getActiveSessions(access) }.getOrDefault(emptyList())
        if (isAttachedToWindow) players.forEach { it.registerCallback(playerChanged, main) }
        changes++
        render()
    }

    private fun render() {
        if (!WidfullNotificationListener.isEnabled(context)) {
            return draw(listOf("no access")) { message("通知アクセスを許可すると表示されます") }
        }
        val player = nowPlaying(players.map { it.playbackState?.state })?.let { players[it] }
            ?: return draw(emptyList()) {}
        val playing = isPlaying(player.playbackState?.state)
        val notification = notificationOf(player)
        val hidden = !isPreview && shown(notification) != Shown.FULL
        // The picture may come with the notification, after the rest
        val pictured = notification?.sbn?.notification?.getLargeIcon() != null
        draw(listOf(player.sessionToken, playing, hidden, pictured, changes)) {
            card(track(player, notification, hidden), player, playing)
        }
    }

    private fun draw(what: List<Any?>, views: () -> Unit) {
        if (what == drawn) return
        drawn = what
        removeAllViews()
        background = null
        setOnClickListener(null)
        isClickable = false
        views()
    }

    private fun full() = LayoutParams(MATCH_PARENT, heightPx)

    private fun notificationOf(player: MediaController): ActiveNotification? {
        val own = WidfullNotificationListener.active().filter {
            it.sbn.packageName == player.packageName &&
                it.sbn.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
        }
        @Suppress("DEPRECATION")
        return own.firstOrNull {
            it.sbn.notification.extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION) ==
                player.sessionToken
        } ?: own.firstOrNull()
    }

    // A player without a notification to say otherwise is taken as private
    private fun shown(notification: ActiveNotification?): Shown = LockContentSettings(context).shown(
        notification?.sbn?.notification?.visibility ?: Notification.VISIBILITY_PRIVATE,
        notification?.userVisibility ?: NotificationListenerService.Ranking.VISIBILITY_NO_OVERRIDE,
    )

    private fun track(player: MediaController, notification: ActiveNotification?, hidden: Boolean): Track {
        val app = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(player.packageName, 0)).toString()
        }.getOrDefault(player.packageName)
        if (hidden) return Track(app, "内容は非表示です", null)
        val data = player.metadata
        fun text(vararg keys: String) =
            keys.firstNotNullOfOrNull { data?.getText(it)?.toString()?.takeIf(String::isNotBlank) }
        val bitmap = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART,
            MediaMetadata.METADATA_KEY_ART,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON,
        ).firstNotNullOfOrNull { data?.getBitmap(it) }
        val picture = bitmap?.let { BitmapDrawable(resources, it) }
            ?: runCatching { notification?.sbn?.notification?.getLargeIcon()?.loadDrawable(context) }.getOrNull()
        return Track(
            text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE) ?: app,
            text(
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
                MediaMetadata.METADATA_KEY_ARTIST,
                MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
            ).orEmpty(),
            picture,
        )
    }

    private fun message(value: String) {
        background = surface()
        val text = TextView(context).apply {
            text = value
            setTextColor(LockScreenViewBuilder.TEXT_MUTED)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        addView(text, full())
    }

    private fun card(track: Track, player: MediaController, playing: Boolean) {
        background = surface()
        // A column of the picture or the words over the buttons needs this height
        val tall = heightDp >= 128
        val picture = track.picture.takeIf { artwork != "none" }
        val behind = picture.takeIf { artwork == "background" }
        if (behind != null) {
            addView(roundedPicture(context, behind, radius.toFloat()), full())
            // Darkens it under the words and the buttons
            val shade = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                if (tall) intArrayOf(shadeOf(0.1f), shadeOf(0.85f)) else intArrayOf(shadeOf(0.6f), shadeOf(0.6f)),
            )
            addView(View(context).apply { background = shade }, full())
        }
        val small = picture.takeIf { artwork == "small" }
        val body = if (tall) column(track, small, behind != null, player, playing) else row(track, small, player, playing)
        addView(body, full())
        setOnClickListener { open(player) }
    }

    private fun row(track: Track, picture: Drawable?, player: MediaController, playing: Boolean): View {
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
        }
        val withPicture = picture != null && widthDp >= 260
        if (picture != null && withPicture) {
            val size = minOf(56, heightDp - 16).coerceAtLeast(0)
            row.addView(roundedPicture(context, picture, dp(8).toFloat()), LinearLayout.LayoutParams(dp(size), dp(size)))
        }
        if (widthDp >= 180) {
            val params = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            if (withPicture) params.marginStart = dp(10)
            params.marginEnd = dp(4)
            row.addView(words(track, Gravity.START), params)
        }
        row.addView(buttons(player, playing, size = 36, gap = 0, skips = widthDp >= 116))
        return row
    }

    private fun column(
        track: Track,
        picture: Drawable?,
        behind: Boolean,
        player: MediaController,
        playing: Boolean,
    ): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            gravity = if (behind) Gravity.BOTTOM else Gravity.CENTER
        }
        val buttons = buttons(player, playing, size = 40, gap = 6, skips = widthDp >= 156)
        val below = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) }
        if (picture != null && widthDp >= 220 && heightDp < 260) {
            // Beside the words, with the buttons at the bottom
            column.gravity = Gravity.TOP
            val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            val size = dp(minOf(72, heightDp - 72))
            head.addView(roundedPicture(context, picture, dp(8).toFloat()), LinearLayout.LayoutParams(size, size))
            head.addView(
                words(track, Gravity.START),
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12) },
            )
            column.addView(head)
            column.addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            column.addView(buttons)
            return column
        }
        // Above the words, as large as the item leaves room for
        val size = minOf(widthDp - 24, heightDp - 120)
        if (picture != null && size >= 40) {
            val image = roundedPicture(context, picture, dp(8).toFloat())
            val params = LinearLayout.LayoutParams(dp(size), dp(size))
            params.gravity = Gravity.CENTER_HORIZONTAL
            column.addView(image, params)
        }
        column.addView(words(track, if (behind) Gravity.START else Gravity.CENTER_HORIZONTAL), below)
        column.addView(buttons, below)
        return column
    }

    private fun words(track: Track, alignment: Int): View {
        val words = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun line(value: String, color: Int, size: Float, face: Typeface) = TextView(context).apply {
            text = value
            setTextColor(color)
            textSize = size
            typeface = face
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = alignment
        }
        words.addView(
            line(track.title, LockScreenViewBuilder.TEXT_PRIMARY, 15f, Typeface.DEFAULT_BOLD),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        if (track.artist.isNotBlank()) {
            words.addView(
                line(track.artist, LockScreenViewBuilder.TEXT_MUTED, 12f, Typeface.DEFAULT),
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
            )
        }
        return words
    }

    private fun buttons(player: MediaController, playing: Boolean, size: Int, gap: Int, skips: Boolean): View {
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
        fun add(glyph: Glyph, name: String, press: () -> Unit) {
            val button = MediaButton(context, glyph).apply {
                contentDescription = name
                setOnClickListener { press() }
            }
            val params = LinearLayout.LayoutParams(dp(size), dp(size))
            if (row.childCount > 0) params.marginStart = dp(gap)
            row.addView(button, params)
        }
        val controls = player.transportControls
        if (skips) add(Glyph.PREVIOUS, "前の曲") { controls.skipToPrevious() }
        if (playing) {
            add(Glyph.PAUSE, "一時停止") { controls.pause() }
        } else {
            add(Glyph.PLAY, "再生") { controls.play() }
        }
        if (skips) add(Glyph.NEXT, "次の曲") { controls.skipToNext() }
        return row
    }

    private fun open(player: MediaController) {
        // The overlay would cover the unlock screen
        if (!isPreview) ActionExecutor.dismissIfConfigured(context, always = true)
        UnlockActivity.launchPlayer(context, player.packageName, player.sessionActivity)
    }

    private fun surface() =
        LockScreenViewBuilder.solidCard(LockScreenViewBuilder.BG_SURFACE, LockScreenViewBuilder.BORDER_COLOR, radius)

    private fun shadeOf(alpha: Float) = Color.argb((alpha * 255).toInt(), 10, 12, 16)

    private fun dp(value: Int) = LockScreenViewBuilder.dp(context, value)
}

private enum class Glyph { PREVIOUS, PLAY, PAUSE, NEXT }

/** A round button with its mark. Play and pause, the middle one, stands on the accent color. */
@SuppressLint("ViewConstructor")
private class MediaButton(context: Context, private val glyph: Glyph) : View(context) {
    private val middle = glyph == Glyph.PLAY || glyph == Glyph.PAUSE
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (middle) Color.rgb(10, 12, 16) else LockScreenViewBuilder.TEXT_PRIMARY
    }
    private val path = Path()

    init {
        if (middle) {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(LockScreenViewBuilder.ACCENT_COLOR)
            }
        }
        val ripple = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        if (ripple.resourceId != 0) foreground = context.getDrawable(ripple.resourceId)
        isClickable = true
    }

    override fun onDraw(canvas: Canvas) {
        // The marks are drawn on a square of 24, which takes 22dp of the button
        val unit = LockScreenViewBuilder.dp(context, 22) / 24f
        canvas.translate(width / 2f - 12 * unit, height / 2f - 12 * unit)
        canvas.scale(unit, unit)
        path.reset()
        fun bar(left: Float, right: Float) = path.addRect(left, 5f, right, 19f, Path.Direction.CW)
        fun triangle(back: Float, point: Float, top: Float) {
            path.moveTo(back, top)
            path.lineTo(point, 12f)
            path.lineTo(back, 24f - top)
            path.close()
        }
        when (glyph) {
            Glyph.PREVIOUS -> {
                bar(6f, 8.4f)
                triangle(20f, 9.6f, 5f)
            }
            Glyph.PLAY -> triangle(7f, 19.5f, 4.5f)
            Glyph.PAUSE -> {
                bar(6.5f, 10.5f)
                bar(13.5f, 17.5f)
            }
            Glyph.NEXT -> {
                bar(15.6f, 18f)
                triangle(4f, 14.4f, 5f)
            }
        }
        canvas.drawPath(path, paint)
    }
}
