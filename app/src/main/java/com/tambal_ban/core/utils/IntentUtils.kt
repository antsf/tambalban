package com.tambal_ban.core.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Utility class for creating intents
 */
object IntentUtils {

    private const val MIN_DIAL_DIGITS = 7
    private const val MAX_DIAL_DIGITS = 15
    private const val DIALABLE_EXTRA_CHARS = " ().-+"

    // Indonesia bounds, shared across apps (workspace ground rule 6).
    private const val MIN_LAT = -11.0
    private const val MAX_LAT = 6.0
    private const val MIN_LON = 95.0
    private const val MAX_LON = 141.0

    /**
     * A phone value is dialable only when it contains a real subscriber
     * number made of digits and ordinary separators. Placeholders and
     * short/lettered values never reach the dialer.
     */
    fun isDialablePhone(phoneNumber: String?): Boolean {
        if (phoneNumber.isNullOrBlank()) return false
        if (phoneNumber.any { !it.isDigit() && it !in DIALABLE_EXTRA_CHARS }) return false
        val digits = phoneNumber.count { it.isDigit() }
        return digits in MIN_DIAL_DIGITS..MAX_DIAL_DIGITS
    }

    /**
     * Stored value reduced to the dial string: leading "+" kept, separators removed.
     * Returns null when [isDialablePhone] fails.
     */
    fun normalizeDialTarget(phoneNumber: String?): String? {
        if (!isDialablePhone(phoneNumber)) return null
        val trimmed = phoneNumber!!.trim()
        val digits = trimmed.filter { it.isDigit() }
        return if (trimmed.startsWith("+")) "+$digits" else digits
    }

    /**
     * Coordinates are only offered for navigation when finite and inside the
     * supported Indonesia bounds.
     */
    fun canNavigateTo(latitude: Double, longitude: Double): Boolean {
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        return latitude in MIN_LAT..MAX_LAT && longitude in MIN_LON..MAX_LON
    }

    /**
     * Create intent to dial phone number (ACTION_DIAL; no permission needed).
     * Returns true when a handler was found and started, so callers can show
     * an honest message instead of failing silently.
     */
    fun dialPhoneNumber(context: Context, phoneNumber: String): Boolean {
        if (!isDialablePhone(phoneNumber)) return false
        val target = normalizeDialTarget(phoneNumber)
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$target")
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    /**
     * Create intent to open navigation to a location. Returns true when a
     * handler was found and started, so callers can show an honest message
     * instead of failing silently.
     */
    fun openNavigation(context: Context, latitude: Double, longitude: Double, label: String? = null): Boolean {
        if (!canNavigateTo(latitude, longitude)) return false

        // Try Google Maps first
        val gmmUri = Uri.parse("google.navigation:q=$latitude,$longitude&mode=d")

        try {
            val mapIntent = Intent(Intent.ACTION_VIEW, gmmUri).apply {
                setPackage("com.google.android.apps.maps")
            }
            if (mapIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapIntent)
                return true
            }
        } catch (e: Exception) {
            // Google Maps not installed
        }

        // Try Waze
        try {
            val wazeUri = Uri.parse("waze://?ll=$latitude,$longitude&navigate=yes")
            val wazeIntent = Intent(Intent.ACTION_VIEW, wazeUri)
            if (wazeIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(wazeIntent)
                return true
            }
        } catch (e: Exception) {
            // Waze not installed
        }

        // Fall back to web browser
        val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude")
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    /**
     * Open settings app
     */
    fun openSettings(context: Context) {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }
}
