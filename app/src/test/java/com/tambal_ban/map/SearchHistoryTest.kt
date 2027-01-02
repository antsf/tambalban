package com.tambal_ban.map

import com.tambal_ban.map.ui.recentAfter
import com.tambal_ban.workshop.data.Workshop
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchHistoryTest {
    private fun workshop(id: String) = Workshop(id, id, 0.0, 0.0)

    @Test
    fun pickedMovesToFrontAndListStaysShort() {
        val recent = listOf("a", "b", "c", "d", "e").map(::workshop)
        assertEquals(listOf("c", "a", "b", "d", "e"), recentAfter(recent, workshop("c")).map { it.id })
        assertEquals(listOf("f", "a", "b", "c", "d"), recentAfter(recent, workshop("f")).map { it.id })
    }
}
