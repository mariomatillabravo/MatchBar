package com.matchbar.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.matchbar.TestClock;
import com.matchbar.exception.ApiException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AddressChangeGuardTest {

    private final TestClock clock = new TestClock();
    private final AddressChangeGuard guard = new AddressChangeGuard(5, clock);

    @BeforeEach
    void gastarLosCincoCambiosDelDia() {
        for (int i = 0; i < 5; i++) guard.onAddressChange("owner");
    }

    @Test
    void elSextoCambioDelDiaSeRechaza() {
        ApiException ex = assertThrows(ApiException.class, () -> guard.onAddressChange("owner"));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
        assertEquals("Has cambiado la dirección demasiadas veces hoy. Inténtalo más tarde.", ex.getMessage());
    }

    @Test
    void alDiaSiguienteSePuedeVolverACambiar() {
        clock.advance(Duration.ofDays(1));

        assertDoesNotThrow(() -> guard.onAddressChange("owner"));
    }

    @Test
    void elCupoDeUnDuenioNoAfectaALosDemas() {
        assertDoesNotThrow(() -> guard.onAddressChange("otro"));
    }
}
