package com.matchbar.app.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoleTest {

    @Test
    fun `reconoce los roles que se usan en la app`() {
        assertEquals(Role.USER, Role.fromName("USER"))
        assertEquals(Role.BAR, Role.fromName("BAR"))
    }

    @Test
    fun `el login de un admin se lee sin error, pero no tiene rol en la app`() {
        val response = Json.decodeFromString<AuthResponse>(
            """{"token":"t","userId":"1","email":"admin@matchbar.com","name":"Admin","role":"ADMIN"}"""
        )

        assertNull(Role.fromName(response.role))
    }

    @Test
    fun `sin rol guardado no hay rol`() {
        assertNull(Role.fromName(null))
    }
}
