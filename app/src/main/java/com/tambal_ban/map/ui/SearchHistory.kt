package com.tambal_ban.map.ui

import android.content.Context
import com.tambal_ban.workshop.data.Workshop
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** [picked] moves to the front; only the last few are kept. */
fun recentAfter(recent: List<Workshop>, picked: Workshop): List<Workshop> =
    (listOf(picked) + recent.filter { it.id != picked.id }).take(5)

/** The workshops last picked from the search page, kept on this phone only. */
class SearchHistory(context: Context) {
    private val prefs = context.getSharedPreferences("search_history", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Workshop.serializer())

    fun all(): List<Workshop> =
        prefs.getString(KEY, null)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

    fun add(workshop: Workshop) {
        prefs.edit().putString(KEY, json.encodeToString(serializer, recentAfter(all(), workshop))).apply()
    }

    fun clear() = prefs.edit().remove(KEY).apply()

    private companion object {
        const val KEY = "recent"
    }
}
