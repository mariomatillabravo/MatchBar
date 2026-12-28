package com.matchbar.app.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarTest {

    @Test
    fun `un bar sin situar en el mapa se lee sin error`() {
        val bar = Json.decodeFromString<Bar>(
            """
            {"id":"b1","name":"Bar Nuevo","address":"Plaza Mayor 1, Madrid","status":"PENDING",
             "latitude":null,"longitude":null,"locationStatus":"PENDING"}
            """
        )

        assertNull(bar.latitude)
        assertNull(bar.longitude)
        assertEquals("PENDING", bar.locationStatus)
    }
}
