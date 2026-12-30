package com.tambal_ban.core.ui

import android.content.Context
import android.content.res.Configuration
import android.view.View
import com.tambal_ban.core.utils.GeoUtils
import com.tambal_ban.databinding.ViewDistancePlateBinding

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.isNight(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** Hidden when the distance is not known. */
fun ViewDistancePlateBinding.show(distanceKm: Double?) {
    val text = distanceKm?.let { GeoUtils.formatDistance(it) }
    root.visibility = if (text == null) View.GONE else View.VISIBLE
    tvDistance.text = text?.substringBefore(' ')
    tvDistanceUnit.text = text?.substringAfter(' ')
}
