package com.matchbar.security;

import com.matchbar.exception.ApiException;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Limita cuántas veces al día puede cambiar de dirección un dueño. Cada cambio
 * es una búsqueda en un servicio externo que solo admite una por segundo entre
 * todos los bares.
 */
@Component
public class AddressChangeGuard {

    private final FixedWindowRateLimiter changes;

    @Autowired
    public AddressChangeGuard(@Value("${matchbar.rate-limit.address-changes-per-day:5}") int maxPerDay) {
        this(maxPerDay, Clock.systemUTC());
    }

    /** Constructor explícito, útil en tests para controlar el reloj. */
    AddressChangeGuard(int maxPerDay, Clock clock) {
        this.changes = new FixedWindowRateLimiter(maxPerDay, Duration.ofDays(1), clock);
    }

    public void onAddressChange(String userId) {
        if (!changes.tryAcquire(userId)) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Has cambiado la dirección demasiadas veces hoy. Inténtalo más tarde.");
        }
    }
}
