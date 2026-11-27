package com.tambal_ban.core.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentUtilsValidationTest {

    // UX-04: dial targets are validated before an intent is built, so a
    // placeholder never reaches the dialer as a misleading action.
    @Test
    fun `stored values with a real subscriber number are dialable`() {
        assertTrue(IntentUtils.isDialablePhone("081234567890"))
        assertTrue(IntentUtils.isDialablePhone("+62 812-3456-7890"))
        assertTrue(IntentUtils.isDialablePhone("(021) 555-0998"))
    }

    @Test
    fun `missing placeholder lettered and too-short values are rejected`() {
        assertFalse(IntentUtils.isDialablePhone(null))
        assertFalse(IntentUtils.isDialablePhone(""))
        assertFalse(IntentUtils.isDialablePhone("   "))
        assertFalse(IntentUtils.isDialablePhone("Nomor WA"))
        assertFalse(IntentUtils.isDialablePhone("Telepon: 0812"))
        assertFalse(IntentUtils.isDialablePhone("12"))
    }

    @Test
    fun `dial target keeps only digits plus optional leading plus`() {
        assertEquals("081234567890", IntentUtils.normalizeDialTarget("081234567890"))
        assertEquals("+6281234567890", IntentUtils.normalizeDialTarget("+62 812-3456-7890"))
        assertEquals("0215550998", IntentUtils.normalizeDialTarget("(021) 555-0998"))
        assertNull(IntentUtils.normalizeDialTarget("Nomor WA"))
        assertNull(IntentUtils.normalizeDialTarget(null))
        assertNull(IntentUtils.normalizeDialTarget("12"))
    }

    @Test
    fun `finite coordinates inside the Indonesia bounds are navigable including the boundary`() {
        assertTrue(IntentUtils.canNavigateTo(-6.2, 106.8))
        assertTrue(IntentUtils.canNavigateTo(-11.0, 95.0))
        assertTrue(IntentUtils.canNavigateTo(6.0, 141.0))
    }

    @Test
    fun `non-finite or out-of-bounds coordinates are not offered for navigation`() {
        assertFalse(IntentUtils.canNavigateTo(Double.NaN, 106.8))
        assertFalse(IntentUtils.canNavigateTo(-6.2, Double.POSITIVE_INFINITY))
        assertFalse(IntentUtils.canNavigateTo(-6.2, Double.NEGATIVE_INFINITY))
        assertFalse(IntentUtils.canNavigateTo(-11.1, 106.8))
        assertFalse(IntentUtils.canNavigateTo(6.1, 106.8))
        assertFalse(IntentUtils.canNavigateTo(-6.2, 94.9))
        assertFalse(IntentUtils.canNavigateTo(-6.2, 141.1))
    }
}
