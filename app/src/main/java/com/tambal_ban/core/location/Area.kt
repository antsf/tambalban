package com.tambal_ban.core.location

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class Area(val street: String?, val city: String?, val province: String?) {
    val label: String get() = listOfNotNull(street, city).joinToString(", ")
}

/** The area around a point in words, from the phone's own geocoder. Null when it has none or is offline. */
suspend fun areaAt(context: Context, lat: Double, lon: Double): Area? = withContext(Dispatchers.IO) {
    runCatching {
        @Suppress("DEPRECATION")
        Geocoder(context, Locale("id", "ID")).getFromLocation(lat, lon, 1)?.firstOrNull()
            ?.let { Area(it.thoroughfare, cityName(it.subAdminArea), provinceName(it.adminArea)) }
    }.getOrNull()
}

/** As the server writes them: "Jakarta Selatan", "DKI Jakarta". */
internal fun cityName(name: String?): String? = name?.removePrefix("Kota ")?.takeIf { it.isNotBlank() }

internal fun provinceName(name: String?): String? =
    if (name?.startsWith("Daerah Khusus") == true && name.endsWith("Jakarta")) "DKI Jakarta" else name?.takeIf { it.isNotBlank() }
