package com.matchbar.service;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.matchbar.TestClock;
import com.matchbar.exception.ApiException;
import com.matchbar.util.MinIntervalThrottle;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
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
    void seIdentificaAnteNominatimYDevuelveLasCoordenadas() {
        nominatim
                .expect(requestTo(startsWith(BASE_URL)))
                .andExpect(header(HttpHeaders.USER_AGENT, USER_AGENT))
                .andExpect(queryParam("countrycodes", "es"))
                .andRespond(withSuccess(PUERTA_DEL_SOL, MediaType.APPLICATION_JSON));

        GeocodingService.Coordinates coordinates = service.geocode("Puerta del Sol, Madrid");

        assertEquals(new GeocodingService.Coordinates(40.4168, -3.7038), coordinates);
        nominatim.verify();
    }

    @Test
    void sinResultadosPideRevisarLaDireccion() {
        nominatim.expect(requestTo(startsWith(BASE_URL))).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        ApiException ex = assertThrows(ApiException.class, () -> service.geocode("Calle Inventada 99, Madrid"));

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatus());
    }

    @Test
    void nuncaHaceMasDeUnaPeticionPorSegundo() {
        nominatim
                .expect(times(2), requestTo(startsWith(BASE_URL)))
                .andRespond(withSuccess(PUERTA_DEL_SOL, MediaType.APPLICATION_JSON));

        service.geocode("Puerta del Sol, Madrid");
        service.geocode("Puerta del Sol, Madrid");

        assertEquals(List.of(Duration.ofSeconds(1)), waits);
        nominatim.verify();
    }
}
