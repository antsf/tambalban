package com.tambal_ban.workshop

import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.matching
import org.junit.Assert.assertEquals
import org.junit.Test

class MatchingTest {
    private val both = Workshop("1", "a", 0.0, 0.0, phone = "08", openingHours = "24 jam")
    private val phoneOnly = Workshop("2", "b", 0.0, 0.0, phone = "08", openingHours = " ")
    private val none = Workshop("3", "c", 0.0, 0.0)
    private val all = listOf(both, phoneOnly, none)

    @Test
    fun filtersNarrowTogether() {
        assertEquals(all, all.matching(withPhone = false, withHours = false))
        assertEquals(listOf(both, phoneOnly), all.matching(withPhone = true, withHours = false))
        assertEquals(listOf(both), all.matching(withPhone = true, withHours = true))
    }
}
