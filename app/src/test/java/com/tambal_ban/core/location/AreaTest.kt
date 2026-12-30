package com.tambal_ban.core.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AreaTest {
    @Test
    fun `names are written as the server writes them`() {
        assertEquals("Jakarta Selatan", cityName("Kota Jakarta Selatan"))
        assertEquals("Kabupaten Sidoarjo", cityName("Kabupaten Sidoarjo"))
        assertEquals("DKI Jakarta", provinceName("Daerah Khusus Ibukota Jakarta"))
        assertEquals("Daerah Istimewa Yogyakarta", provinceName("Daerah Istimewa Yogyakarta"))
        assertNull(cityName(null))
        assertNull(provinceName(""))
    }
}
