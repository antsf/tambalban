package com.tambal_ban.workshop.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class JoinNamesTest {
    @Test
    fun `names are joined as an Indonesian list`() {
        assertEquals("", joinNames(emptyList()))
        assertEquals("alamat", joinNames(listOf("alamat")))
        assertEquals("alamat dan telepon", joinNames(listOf("alamat", "telepon")))
        assertEquals("alamat, telepon, dan jam buka", joinNames(listOf("alamat", "telepon", "jam buka")))
    }
}
