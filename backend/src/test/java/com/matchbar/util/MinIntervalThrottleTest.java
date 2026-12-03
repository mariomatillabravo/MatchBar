package com.matchbar.util;

import com.matchbar.TestClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MinIntervalThrottleTest {

    private final TestClock clock = new TestClock();
    private final List<Duration> waits = new ArrayList<>();
    private final MinIntervalThrottle throttle = new MinIntervalThrottle(Duration.ofSeconds(1), clock, wait -> {
        waits.add(wait);
        clock.advance(wait);
    });

    @Test
    void laPrimeraLlamadaNoEspera() throws InterruptedException {
        throttle.acquire();

        assertEquals(List.of(), waits);
    }

    @Test
    void unaLlamadaDemasiadoProntoEsperaLoQueFaltaDelIntervalo() throws InterruptedException {
        throttle.acquire();
        clock.advance(Duration.ofMillis(300));

        throttle.acquire();

        assertEquals(List.of(Duration.ofMillis(700)), waits);
    }

    @Test
    void siYaHaPasadoElIntervaloNoEspera() throws InterruptedException {
        throttle.acquire();
        clock.advance(Duration.ofSeconds(1));

        throttle.acquire();

        assertEquals(List.of(), waits);
    }

    @Test
    void lasLlamadasSeguidasQuedanEspaciadas() throws InterruptedException {
        throttle.acquire();
        throttle.acquire();
        throttle.acquire();

        assertEquals(List.of(Duration.ofSeconds(1), Duration.ofSeconds(1)), waits);
    }
}
