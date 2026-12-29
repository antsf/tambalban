package com.tambal_ban.core.utils

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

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
}
