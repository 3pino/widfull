package dev.widfull.plugin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.util.Base64
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import java.io.ByteArrayOutputStream

/** The lists of the settings screen show icons at 32dp: sharp on a 3x screen. */
private const val ICON_PX = 96

/** The icon as a base64 PNG, or null when it cannot be drawn. */
fun iconPng(icon: Drawable): String? = runCatching {
    val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
    icon.setBounds(0, 0, ICON_PX, ICON_PX)
    icon.draw(Canvas(bitmap))
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    bitmap.recycle()
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

/** A view of [picture] which fills its size, with rounded corners. */
fun roundedPicture(context: Context, picture: Drawable, corner: Float) = ImageView(context).apply {
    setImageDrawable(picture)
    scaleType = ImageView.ScaleType.CENTER_CROP
    outlineProvider = roundedOutline(corner)
    clipToOutline = true
}

fun roundedOutline(corner: Float) = object : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, corner)
    }
}
