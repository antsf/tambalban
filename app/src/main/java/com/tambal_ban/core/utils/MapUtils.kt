package com.tambal_ban.core.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import androidx.core.content.res.ResourcesCompat
import com.tambal_ban.R
import com.tambal_ban.core.ui.dp

/**
 * T008: Map utility for osmdroid styling and geometry operations.
 */
object MapUtils {
    /** Softens the map colors by day; by night turns the map dark so it does not glare. */
    fun getColorFilter(night: Boolean): ColorMatrixColorFilter {
        val matrix = ColorMatrix().apply { setSaturation(if (night) 0f else 0.6f) }
        val scale = if (night) -0.8f else 1f
        val offset = if (night) 225f else 10f
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    scale, 0f, 0f, 0f, offset,
                    0f, scale, 0f, 0f, offset,
                    0f, 0f, scale, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        return ColorMatrixColorFilter(matrix)
    }

    fun selectedMarker(context: Context): BitmapDrawable {
        val signal = context.getColor(R.color.signal)
        return circleIcon(context, 48, 13, signal, context.getColor(R.color.ink), 4, signal)
    }

    fun locationDot(context: Context): BitmapDrawable =
        circleIcon(context, 20, 3, context.getColor(R.color.user_location), Color.WHITE, 7, 0x472563EB)

    /** A disc with a rim inside [sizeDp] and a ring around it: the tyre marker, a cluster, or the location dot. */
    fun circleIcon(
        context: Context, sizeDp: Int, rimDp: Int, fill: Int, rim: Int, ringDp: Int, ring: Int, text: String? = null
    ): BitmapDrawable {
        val radius = context.dp(sizeDp) / 2f
        val center = radius + context.dp(ringDp)
        val bitmap = Bitmap.createBitmap((center * 2).toInt(), (center * 2).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(center, center, center, paint.apply { color = ring })
        canvas.drawCircle(center, center, radius, paint.apply { color = rim })
        canvas.drawCircle(center, center, radius - context.dp(rimDp), paint.apply { color = fill })
        if (text != null) {
            paint.color = rim
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = ResourcesCompat.getFont(context, R.font.passion_one)
            paint.textSize = context.dp(if (text.length > 2) 16 else 20).toFloat()
            canvas.drawText(text, center, center - (paint.ascent() + paint.descent()) / 2, paint)
        }
        return BitmapDrawable(context.resources, bitmap)
    }
}
