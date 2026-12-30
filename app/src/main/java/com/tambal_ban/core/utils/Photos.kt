package com.tambal_ban.core.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** The server takes JPG, PNG or WebP up to 5 MB; phones make bigger ones, and HEIC. Null when it cannot be read. */
suspend fun jpegBytes(context: Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
    val request = ImageRequest.Builder(context).data(uri).size(1600).allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build()
    val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@withContext null
    ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}
