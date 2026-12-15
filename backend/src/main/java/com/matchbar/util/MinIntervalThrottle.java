package com.matchbar.util;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Espacia las llamadas a un servicio externo: entre dos consecutivas pasa al
 * menos {@code minInterval}, y quien llega antes espera lo que falte. Las
 * llamadas simultáneas pasan de una en una.
 *
 * Vive en la memoria de cada instancia: con varias réplicas de la API cada una
 * lleva su propio ritmo.
 */
public class MinIntervalThrottle {

    /** Cómo se espera; los tests la sustituyen para no dormir de verdad. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private final Duration minInterval;
    private final Clock clock;
    private final Sleeper sleeper;
    private Instant nextAllowed = Instant.MIN;

    public MinIntervalThrottle(Duration minInterval) {
        this(minInterval, Clock.systemUTC(), Thread::sleep);
    }

    public MinIntervalThrottle(Duration minInterval, Clock clock, Sleeper sleeper) {
        this.minInterval = minInterval;
        this.clock = clock;
        this.sleeper = sleeper;
    }

    /** Espera, si hace falta, hasta que se pueda hacer la siguiente llamada. */
    public synchronized void acquire() throws InterruptedException {
        Instant now = clock.instant();
        if (now.isBefore(nextAllowed)) {
            sleeper.sleep(Duration.between(now, nextAllowed));
        }
        nextAllowed = clock.instant().plus(minInterval);
    }
}
