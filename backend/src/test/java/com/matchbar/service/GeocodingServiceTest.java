package com.matchbar.service;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.matchbar.TestClock;
import com.matchbar.util.MinIntervalThrottle;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

class GeocodingServiceTest {

    private static final String BASE_URL = "https://nominatim.test/search";
    private static final String USER_AGENT = "MatchBar/1.0 (+https://github.com/mariomatillabravo/MatchBar)";
    private static final String PUERTA_DEL_SOL = """
            [{"lat": "40.4168", "lon": "-3.7038", "display_name": "Puerta del Sol, Madrid"}]
            """;

    private final RestTemplate restTemplate = new RestTemplate();
    private final MockRestServiceServer nominatim =
            MockRestServiceServer.bindTo(restTemplate).build();
    private final TestClock clock = new TestClock();
    private final List<Duration> waits = new ArrayList<>();
    private final GeocodingService service = new GeocodingService(
            restTemplate, BASE_URL, USER_AGENT, "es", new MinIntervalThrottle(Duration.ofSeconds(1), clock, wait -> {
                waits.add(wait);
                clock.advance(wait);
            }));

    @Test
    void seIdentificaAnteNominatimYDevuelveLasCoordenadas() throws InterruptedException {
        nominatim
                .expect(requestTo(startsWith(BASE_URL)))
                .andExpect(header(HttpHeaders.USER_AGENT, USER_AGENT))
                .andExpect(queryParam("countrycodes", "es"))
                .andRespond(withSuccess(PUERTA_DEL_SOL, MediaType.APPLICATION_JSON));

        Optional<GeocodingService.Coordinates> found = service.geocode("Puerta del Sol, Madrid");

        assertEquals(Optional.of(new GeocodingService.Coordinates(40.4168, -3.7038)), found);
        nominatim.verify();
    }

    @Test
    void cualquierCaracterDeLaDireccionLlegaTalCualANominatim() throws InterruptedException {
        nominatim
                .expect(requestTo(startsWith(BASE_URL + "?q=Calle%20%7B1%7D%20%26%20limit%3D9%20%2B%20100%25&")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        service.geocode("Calle {1} & limit=9 + 100%");

        nominatim.verify();
    }

    @Test
    void unaDireccionDesconocidaNoTieneCoordenadas() throws InterruptedException {
        nominatim.expect(requestTo(startsWith(BASE_URL))).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertEquals(Optional.empty(), service.geocode("Calle Inventada 99, Madrid"));
    }

    @Test
    void unaDireccionSinNadaQueBuscarNoEsUnaAveria() throws InterruptedException {
        nominatim.expect(requestTo(startsWith(BASE_URL))).andRespond(withBadRequest());

        assertEquals(Optional.empty(), service.geocode("\u00a0"));
    }

    @Test
    void siNominatimNoRespondeNoSeConfundeConUnaDireccionDesconocida() {
        nominatim.expect(requestTo(startsWith(BASE_URL))).andRespond(withServiceUnavailable());

        assertThrows(RestClientException.class, () -> service.geocode("Puerta del Sol, Madrid"));
    }

    @Test
    void nuncaHaceMasDeUnaPeticionPorSegundo() throws InterruptedException {
        nominatim
                .expect(times(2), requestTo(startsWith(BASE_URL)))
                .andRespond(withSuccess(PUERTA_DEL_SOL, MediaType.APPLICATION_JSON));

        service.geocode("Puerta del Sol, Madrid");
        service.geocode("Puerta del Sol, Madrid");

        assertEquals(List.of(Duration.ofSeconds(1)), waits);
        nominatim.verify();
    }
}
