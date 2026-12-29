package com.tambal_ban.map.ui

import com.tambal_ban.workshop.data.Workshop
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkerClustersTest {
    // a and b are about 40 m apart, c is about 11 km away
    private val a = Workshop(id = "a", name = "A", lat = -6.2000, lon = 106.8000)
    private val b = Workshop(id = "b", name = "B", lat = -6.2003, lon = 106.8002)
    private val c = Workshop(id = "c", name = "C", lat = -6.3000, lon = 106.8000)
    private val world = 256.0 * (1 shl 14) // zoom 14
    private val all = listOf(a, b, c)

    @Test
    fun `close workshops are grouped and far ones are not`() =
        assertEquals(listOf(listOf(a, b), listOf(c)), clusterWorkshops(all, world, 80, null))

    @Test
    fun `the selected workshop leaves its group and comes first`() =
        assertEquals(listOf(listOf(b), listOf(a), listOf(c)), clusterWorkshops(all, world, 80, "b"))

    @Test
    fun `nothing is grouped without a minimum gap`() =
        assertEquals(listOf(listOf(a), listOf(b), listOf(c)), clusterWorkshops(all, world, 0, null))
}
