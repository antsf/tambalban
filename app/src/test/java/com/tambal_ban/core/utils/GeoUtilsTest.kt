package com.tambal_ban.core.utils

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class GeoUtilsTest {

    private lateinit var originalLocale: Locale
    private lateinit var originalDisplayLocale: Locale
    private lateinit var originalFormatLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        originalDisplayLocale = Locale.getDefault(Locale.Category.DISPLAY)
        originalFormatLocale = Locale.getDefault(Locale.Category.FORMAT)
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
        Locale.setDefault(Locale.Category.DISPLAY, originalDisplayLocale)
        Locale.setDefault(Locale.Category.FORMAT, originalFormatLocale)
    }

    @Test
    fun `identical coordinates have zero distance`() {
        assertEquals(0.0, GeoUtils.calculateDistance(-6.2088, 106.8456, -6.2088, 106.8456), 0.0)
    }

    @Test
    fun `one degree along the equator is about 111 point 195 kilometers`() {
        // Known spherical equatorial arc length; tolerance is one meter.
        assertEquals(111.195, GeoUtils.calculateDistance(0.0, 0.0, 0.0, 1.0), 0.001)
    }

    @Test
    fun `distance between Jakarta and Surabaya is symmetric`() {
        val jakartaToSurabaya = GeoUtils.calculateDistance(-6.2088, 106.8456, -7.2575, 112.7521)
        val surabayaToJakarta = GeoUtils.calculateDistance(-7.2575, 112.7521, -6.2088, 106.8456)

        assertEquals(jakartaToSurabaya, surabayaToJakarta, 1e-9)
    }

    @Test
    fun `antimeridian crossing takes the short route`() {
        // These equatorial points are 0.2 degrees apart, about 22.239 km, not a world circuit.
        assertEquals(22.239, GeoUtils.calculateDistance(0.0, 179.9, 0.0, -179.9), 0.001)
    }

    @Test
    fun `distances below one kilometer use whole meters`() {
        assertEquals("457 m", GeoUtils.formatDistance(0.4567))
        assertEquals("999 m", GeoUtils.formatDistance(0.999))
    }

    @Test
    fun `exactly one kilometer uses kilometers`() {
        assertEquals("1.0 km", GeoUtils.formatDistance(1.0))
    }

    @Test
    fun `kilometers round to one decimal place`() {
        assertEquals("1.2 km", GeoUtils.formatDistance(1.24))
        assertEquals("1.3 km", GeoUtils.formatDistance(1.26))
    }

    @Test
    fun `zero distance formats as zero meters`() {
        assertEquals("0 m", GeoUtils.formatDistance(0.0))
    }
}
