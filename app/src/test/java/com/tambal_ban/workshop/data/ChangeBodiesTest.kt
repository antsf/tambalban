package com.tambal_ban.workshop.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangeBodiesTest {
    @Test
    fun `the data form is sent whole, with every service as a real boolean`() {
        val body = ChangeBodies.data(" Ban Ana ", "", "0812", true, "24 jam", setOf("car_tyres"), null, "")
        assertEquals("Ban Ana", body["name"]!!.jsonPrimitive.content)
        assertEquals("", body["address"]!!.jsonPrimitive.content)
        assertTrue(body["car_tyres"]!!.jsonPrimitive.boolean)
        assertFalse(body["motorcycle_tyres"]!!.jsonPrimitive.boolean)
        assertEquals(8, ChangeBodies.SERVICES.count { it in body })
        assertFalse("image_url" in body)
    }

    @Test
    fun `numbers match however they are written`() {
        assertTrue(ChangeBodies.sameNumber("0812-3456", "+62 812 3456"))
        assertFalse(ChangeBodies.sameNumber("", ""))
        assertFalse(ChangeBodies.sameNumber("0812", null))
    }

    @Test
    fun `a move is measured in metres`() {
        assertEquals(111, ChangeBodies.movedMeters(-6.25, 106.79, -6.251, 106.79))
    }

    @Test
    fun `server fields decode, absent services stay off`() {
        val fields = Json { ignoreUnknownKeys = true }
            .decodeFromString<WorkshopFields>("""{"id":"x","name":"A","lat":1.0,"lon":2.0,"car_tyres":true,"whatsapp":null}""")
        assertEquals(setOf("car_tyres"), fields.services())
    }
}
