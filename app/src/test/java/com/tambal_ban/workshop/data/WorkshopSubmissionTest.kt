package com.tambal_ban.workshop.data

import com.tambal_ban.workshop.ui.isPhone
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkshopSubmissionTest {
    @Test
    fun `empty fields are left out, the server refuses null`() {
        assertEquals(
            """{"name":"A B","lat":-6.2,"lon":106.8,"car_tyres":true}""",
            Json.encodeToString(WorkshopSubmission("A B", -6.2, 106.8, carTyres = true))
        )
    }

    @Test
    fun `phone numbers may have separators but no letters`() {
        assertTrue(isPhone("+62 812-3456-789"))
        assertTrue(isPhone("(021) 123456"))
        assertFalse(isPhone("abc"))
        assertFalse(isPhone("12"))
    }
}
