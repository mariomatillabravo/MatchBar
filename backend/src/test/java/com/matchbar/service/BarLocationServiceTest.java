package com.matchbar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.matchbar.TestClock;
import com.matchbar.entity.Bar;
import com.matchbar.repository.BarRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.web.client.ResourceAccessException;

class BarLocationServiceTest {

    private static final String ADDRESS = "Plaza Mayor 1, Madrid";

    private final BarRepository barRepository = mock(BarRepository.class);
    private final GeocodingService geocodingService = mock(GeocodingService.class);
    private final TestClock clock = new TestClock();
    private final BarLocationService service = new BarLocationService(barRepository, geocodingService, clock);

    @BeforeEach
    void unBarEnLaCola() {
        queueContains(Bar.builder().id("b1").address(ADDRESS).build());
    }

    @Test
    void pedirLaUbicacionPoneElBarEnLaColaYConservaSuPunto() {
        GeoJsonPoint before = new GeoJsonPoint(-3.70, 40.45);
        Bar bar = Bar.builder()
                .location(before)
                .locationStatus(Bar.LocationStatus.FOUND)
                .build();

        service.requestLocation(bar);

        assertEquals(Bar.LocationStatus.PENDING, bar.getLocationStatus());
        assertEquals(clock.instant(), bar.getLocationRequestedAt());
        assertEquals(before, bar.getLocation());
    }

    @Test
    void situaElBarEnElPuntoDeSuDireccion() throws InterruptedException {
        when(geocodingService.geocode(ADDRESS))
                .thenReturn(Optional.of(new GeocodingService.Coordinates(40.4155, -3.7074)));

        service.locateNext();

        verify(barRepository)
                .markLocated(
                        "b1",
                        ADDRESS,
                        new BigDecimal("40.4155"),
                        new BigDecimal("-3.7074"),
                        new GeoJsonPoint(-3.7074, 40.4155));
    }

    @Test
    void siLaDireccionNoSeEncuentraQuedaMarcadaParaCorregirla() throws InterruptedException {
        when(geocodingService.geocode(ADDRESS)).thenReturn(Optional.empty());

        service.locateNext();

        verify(barRepository).markAddressNotFound("b1", ADDRESS);
        verify(barRepository, never()).markLocated(any(), any(), any(), any(), any());
    }

    @Test
    void conLaColaVaciaNoBuscaNada() {
        queueContains(null);

        service.locateNext();

        verifyNoInteractions(geocodingService);
    }

    @Test
    void siElServicioFallaNoSeInsisteEnCincoMinutosYElBarCedeSuTurno() throws InterruptedException {
        Instant endOfPause = clock.instant().plus(Duration.ofMinutes(5));
        when(geocodingService.geocode(ADDRESS)).thenThrow(new ResourceAccessException("sin respuesta"));

        service.locateNext();
        clock.advance(Duration.ofMinutes(5).minusSeconds(1));
        service.locateNext();

        verify(geocodingService, times(1)).geocode(ADDRESS);
        verify(barRepository).updateLocationRequestedAt("b1", endOfPause);
        verify(barRepository, never()).markAddressNotFound(any(), any());
    }

    @Test
    void unErrorInesperadoConUnaDireccionNoBloqueaLaCola() throws InterruptedException {
        when(geocodingService.geocode(ADDRESS)).thenThrow(new IllegalStateException("no previsto"));

        service.locateNext();

        verify(barRepository).updateLocationRequestedAt("b1", clock.instant().plus(Duration.ofMinutes(5)));
    }

    @Test
    void pasadaLaPausaVuelveAIntentarlo() throws InterruptedException {
        when(geocodingService.geocode(ADDRESS))
                .thenThrow(new ResourceAccessException("sin respuesta"))
                .thenReturn(Optional.of(new GeocodingService.Coordinates(40.4155, -3.7074)));

        service.locateNext();
        clock.advance(Duration.ofMinutes(5));
        service.locateNext();

        verify(barRepository).markLocated(any(), any(), any(), any(), any());
    }

    @Test
    void alApagarseLaApiElBarSigueEnLaCola() throws InterruptedException {
        when(geocodingService.geocode(ADDRESS)).thenThrow(new InterruptedException());

        service.locateNext();

        assertTrue(Thread.interrupted());
        verify(barRepository, never()).markLocated(any(), any(), any(), any(), any());
        verify(barRepository, never()).markAddressNotFound(any(), any());
    }

    private void queueContains(Bar bar) {
        when(barRepository.findFirstByLocationStatusOrderByLocationRequestedAtAsc(Bar.LocationStatus.PENDING))
                .thenReturn(Optional.ofNullable(bar));
    }
}
