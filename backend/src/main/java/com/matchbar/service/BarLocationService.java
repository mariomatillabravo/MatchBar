package com.matchbar.service;

import com.matchbar.entity.Bar;
import com.matchbar.repository.BarRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Busca en el mapa la dirección de los bares, de uno en uno y aparte de las
 * peticiones: el servicio externo solo admite una búsqueda por segundo, y quien
 * guarda su ficha no tiene que esperar a los demás.
 *
 * La cola son los propios bares con la ubicación pendiente, así que un reinicio
 * no pierde ninguno. Con varias réplicas de la API, cada una llevaría su ritmo.
 */
@Slf4j
@Service
public class BarLocationService {

    private static final long CHECK_EVERY_MS = 1_000;
    private static final Duration PAUSE_AFTER_FAILURE = Duration.ofMinutes(5);

    private final BarRepository barRepository;
    private final GeocodingService geocodingService;
    private final Clock clock;
    private Instant pausedUntil = Instant.MIN;

    @Autowired
    public BarLocationService(BarRepository barRepository, GeocodingService geocodingService) {
        this(barRepository, geocodingService, Clock.systemUTC());
    }

    /** Constructor explícito, útil en tests para controlar el reloj. */
    BarLocationService(BarRepository barRepository, GeocodingService geocodingService, Clock clock) {
        this.barRepository = barRepository;
        this.geocodingService = geocodingService;
        this.clock = clock;
    }

    /** Pone el bar en la cola; al guardarlo, su dirección se buscará. Conserva el punto que tuviera. */
    public void requestLocation(Bar bar) {
        bar.setLocationStatus(Bar.LocationStatus.PENDING);
        bar.setLocationRequestedAt(clock.instant());
    }

    /** Sitúa el bar que más tiempo lleva en la cola, si hay alguno. */
    @Scheduled(fixedDelay = CHECK_EVERY_MS)
    public void locateNext() {
        if (clock.instant().isBefore(pausedUntil)) return;
        barRepository
                .findFirstByLocationStatusOrderByLocationRequestedAtAsc(Bar.LocationStatus.PENDING)
                .ifPresent(this::locate);
    }

    private void locate(Bar bar) {
        try {
            geocodingService
                    .geocode(bar.getAddress())
                    .ifPresentOrElse(
                            found -> barRepository.markLocated(
                                    bar.getId(),
                                    bar.getAddress(),
                                    BigDecimal.valueOf(found.latitude()),
                                    BigDecimal.valueOf(found.longitude()),
                                    new GeoJsonPoint(found.longitude(), found.latitude())),
                            () -> barRepository.markAddressNotFound(bar.getId(), bar.getAddress()));
        } catch (RuntimeException e) {
            // Insistir empeoraría una caída o un bloqueo del servicio. El bar cede el turno a los
            // que lleguen durante la pausa: si el problema es solo suyo, no frena la cola.
            log.error(
                    "[BarLocation] Búsqueda fallida, se reintenta en {} min: {}",
                    PAUSE_AFTER_FAILURE.toMinutes(),
                    e.toString());
            pausedUntil = clock.instant().plus(PAUSE_AFTER_FAILURE);
            barRepository.updateLocationRequestedAt(bar.getId(), pausedUntil);
        } catch (InterruptedException e) {
            // La API se está apagando: el bar sigue en la cola para el próximo arranque.
            Thread.currentThread().interrupt();
        }
    }
}
