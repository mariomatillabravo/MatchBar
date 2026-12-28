package com.matchbar.app.ui.screens.bar

import com.matchbar.app.data.model.Bar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressHintTest {

    @Test
    fun `mientras se busca la direccion lo dice`() {
        assertEquals("Estamos buscando esta dirección en el mapa…", addressHint(bar("PENDING"), ADDRESS))
    }

    @Test
    fun `cuando el bar esta situado lo confirma`() {
        assertEquals("Tu bar está situado en el mapa.", addressHint(bar("FOUND"), ADDRESS))
    }

    @Test
    fun `si no se encuentra pide revisarla y marca el campo`() {
        val bar = bar("NOT_FOUND")

        assertEquals(
            "No encontramos esta dirección. Revisa la calle, el número y la ciudad.",
            addressHint(bar, "$ADDRESS ")
        )
        assertTrue(isAddressNotFound(bar, "$ADDRESS "))
    }

    @Test
    fun `al escribir otra direccion deja de avisar de la anterior`() {
        val bar = bar("NOT_FOUND")

        assertEquals(addressHint(null, ""), addressHint(bar, "Plaza Mayor 2, Madrid"))
        assertFalse(isAddressNotFound(bar, "Plaza Mayor 2, Madrid"))
    }

    private fun bar(locationStatus: String) =
        Bar(id = "b1", name = "Bar", address = ADDRESS, status = "PENDING", locationStatus = locationStatus)

    private companion object {
        const val ADDRESS = "Plaza Mayor 1, Madrid"
    }
}
