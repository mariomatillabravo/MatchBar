package com.matchbar.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matchbar.util.MinIntervalThrottle;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Convierte una dirección de texto (calle, número, ciudad) en coordenadas
 * geográficas usando Nominatim (OpenStreetMap). Gratuito y sin API key.
 *
 * El usuario final nunca ve latitud/longitud: solo escribe la dirección y
 * aquí se resuelve el punto exacto del mapa.
 *
 * Respeta la política de uso de Nominatim: se identifica con un User-Agent
 * propio y hace como mucho una petición por segundo.
 */
@Service
public class GeocodingService {

    private static final Duration NOMINATIM_MIN_INTERVAL = Duration.ofSeconds(1);

    private final RestTemplate geocodingRestTemplate;
    private final String baseUrl;
    private final String userAgent;
    private final String countryCodes;
    private final MinIntervalThrottle throttle;

    @Autowired
    public GeocodingService(
            RestTemplate geocodingRestTemplate,
            @Value("${matchbar.geocoding.base-url}") String baseUrl,
            @Value("${matchbar.geocoding.user-agent}") String userAgent,
            @Value("${matchbar.geocoding.country-codes:}") String countryCodes) {
        this(geocodingRestTemplate, baseUrl, userAgent, countryCodes, new MinIntervalThrottle(NOMINATIM_MIN_INTERVAL));
    }

    /** Constructor explícito, útil en tests para controlar el ritmo. */
    GeocodingService(
            RestTemplate geocodingRestTemplate,
            String baseUrl,
            String userAgent,
            String countryCodes,
            MinIntervalThrottle throttle) {
        this.geocodingRestTemplate = geocodingRestTemplate;
        this.baseUrl = baseUrl;
        this.userAgent = userAgent;
        this.countryCodes = countryCodes;
        this.throttle = throttle;
    }

    /** Coordenadas resueltas para una dirección. */
    public record Coordinates(double latitude, double longitude) {}

    /**
     * El punto de esa dirección, o vacío si Nominatim no la conoce. Espera su
     * turno si la búsqueda anterior es muy reciente: no se llama desde la petición
     * de un usuario, sino desde {@link BarLocationService}.
     *
     * @throws RestClientException si Nominatim no responde o nos rechaza
     */
    public Optional<Coordinates> geocode(String address) throws InterruptedException {
        // La dirección entra como variable para que se codifique entera: puede llevar {, & o +.
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(baseUrl)
                .queryParam("q", "{address}")
                .queryParam("format", "jsonv2")
                .queryParam("limit", 1)
                .queryParam("addressdetails", 0);
        if (countryCodes != null && !countryCodes.isBlank()) {
            uri.queryParam("countrycodes", countryCodes);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.USER_AGENT, userAgent);
        headers.set(HttpHeaders.ACCEPT_LANGUAGE, "es");

        throttle.acquire();
        try {
            NominatimResult[] results = geocodingRestTemplate
                    .exchange(
                            uri.encode().buildAndExpand(address.trim()).toUri(),
                            HttpMethod.GET,
                            new HttpEntity<>(headers),
                            NominatimResult[].class)
                    .getBody();
            if (results == null || results.length == 0) return Optional.empty();
            return Optional.of(new Coordinates(results[0].lat(), results[0].lon()));
        } catch (HttpClientErrorException.BadRequest e) {
            // Así responde si no hay nada que buscar (p. ej. solo espacios especiales).
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record NominatimResult(double lat, double lon) {}
}
