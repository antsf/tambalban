package com.tambal_ban.core.network

import android.content.Context
import com.tambal_ban.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.Response
import java.io.IOException

/** The server turned the request down; [message] is its own Indonesian text, when it gave one. */
class ServerError(message: String?) : Exception(message)

fun Response<*>.serverError() = ServerError(
    runCatching { Json.parseToJsonElement(errorBody()!!.string()).jsonObject["error"]!!.jsonPrimitive.content }.getOrNull()
)

fun Throwable.userMessage(context: Context, fallback: Int): String =
    (this as? ServerError)?.message ?: context.getString(if (this is IOException) R.string.error_no_connection else fallback)
