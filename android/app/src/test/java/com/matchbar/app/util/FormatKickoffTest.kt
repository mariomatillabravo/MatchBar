package com.matchbar.app.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class FormatKickoffTest {

    private val kickoff = "2026-12-05T20:00:00Z"

    @Test
    fun `muestra la hora local de cada zona`() {
        assertEquals("21:00", formatKickoff(kickoff, ZoneId.of("Europe/Madrid")).takeLast(5))
        assertEquals("20:00", formatKickoff(kickoff, ZoneId.of("Atlantic/Canary")).takeLast(5))
    }

    @Test
    fun `un texto que no es una fecha se devuelve tal cual`() {
        assertEquals("pronto", formatKickoff("pronto", ZoneId.of("Europe/Madrid")))
    }
}
