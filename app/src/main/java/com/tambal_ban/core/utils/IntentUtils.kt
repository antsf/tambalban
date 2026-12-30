package com.tambal_ban.core.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Utility class for creating intents
 */
object IntentUtils {

    /** Asking first with resolveActivity fails on Android 11+, so start it and see. */
    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    /** Opens the dialer; false when the device has none. */
    fun dialPhoneNumber(context: Context, phoneNumber: String): Boolean =
        tryStart(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phoneNumber, null)))

    /**
     * Create intent to call phone number directly (requires CALL_PHONE permission)
     */
    fun callPhoneNumber(context: Context, phoneNumber: String) {
        val intent = Intent(Intent.ACTION_CALL).apply {
            data = Uri.parse("tel:$phoneNumber")
        }
        try {
            context.startActivity(intent)
        } catch (e: SecurityException) {
            // Fall back to dial if permission not granted
            dialPhoneNumber(context, phoneNumber)
        }
    }

    /**
     * Create intent to open navigation to a location
     */
    fun openNavigation(context: Context, latitude: Double, longitude: Double, label: String? = null) {
        val maps = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$latitude,$longitude&mode=d"))
            .setPackage("com.google.android.apps.maps")
        val waze = Intent(Intent.ACTION_VIEW, Uri.parse("waze://?ll=$latitude,$longitude&navigate=yes"))
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude"))
        tryStart(context, maps) || tryStart(context, waze) || tryStart(context, web)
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

