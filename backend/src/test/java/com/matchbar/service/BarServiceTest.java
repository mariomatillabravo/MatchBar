package com.matchbar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.matchbar.dto.request.BarUpsertRequest;
import com.matchbar.dto.response.BarResponse;
import com.matchbar.entity.Bar;
import com.matchbar.entity.Review;
import com.matchbar.entity.User;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.BarRepository;
import com.matchbar.repository.BroadcastRepository;
import com.matchbar.repository.FavoriteRepository;
import com.matchbar.repository.ReviewRepository;
import com.matchbar.repository.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BarServiceTest {

    @Mock
    BarRepository barRepository;

    @Mock
    UserRepository userRepository;

    @Mock
    ReviewRepository reviewRepository;

    @Mock
    BroadcastRepository broadcastRepository;

    @Mock
    MongoTemplate mongoTemplate;

    @Mock
    GeocodingService geocodingService;

    @Mock
    ImageService imageService;

    @Mock
    LicenseDocService licenseDocService;

    @Mock
    FavoriteRepository favoriteRepository;

    @InjectMocks
    BarService barService;

    private Bar bar;

    @BeforeEach
    void setUp() {
        when(userRepository.findById("owner"))
                .thenReturn(Optional.of(
                        User.builder().id("owner").role(User.Role.BAR).build()));
        bar = Bar.builder()
                .id("b1")
                .userId("owner")
                .name("El Rincón del Hincha")
                .description("Bar de fútbol")
                .address("Calle Bravo Murillo 56, Madrid")
                .location(new GeoJsonPoint(-3.70, 40.45))
                .build();
        when(barRepository.findByUserId("owner")).thenReturn(Optional.of(bar));
        when(barRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(geocodingService.geocode(any())).thenReturn(new GeocodingService.Coordinates(40.41, -3.70));
    }

    @Test
    void unBarAprobadoQueCambiaDeNombreVuelveARevision() {
        bar.setStatus(Bar.Status.APPROVED);

        save("Bar Nuevo", "Calle Bravo Murillo 56, Madrid", "Bar de fútbol");

        assertEquals(Bar.Status.PENDING, bar.getStatus());
    }

    @Test
    void unBarAprobadoQueCambiaDeDireccionVuelveARevision() {
        bar.setStatus(Bar.Status.APPROVED);

        save("El Rincón del Hincha", "Plaza Mayor 1, Madrid", "Bar de fútbol");

        assertEquals(Bar.Status.PENDING, bar.getStatus());
    }

    @Test
    void cambiarSoloLaDescripcionNoRequiereRevision() {
        bar.setStatus(Bar.Status.APPROVED);

        save("El Rincón del Hincha", "Calle Bravo Murillo 56, Madrid", "Ahora con terraza");

        assertEquals(Bar.Status.APPROVED, bar.getStatus());
    }

    @Test
    void cambiosDeMayusculasOEspaciosNoCuentanComoCambio() {
        bar.setStatus(Bar.Status.APPROVED);

        save(" el rincón del hincha ", "calle bravo murillo 56, madrid", "Bar de fútbol");

        assertEquals(Bar.Status.APPROVED, bar.getStatus());
    }

    @Test
    void unBarRechazadoQueEditaSuFichaSeReenviaARevision() {
        bar.setStatus(Bar.Status.REJECTED);

        save("El Rincón del Hincha", "Calle Bravo Murillo 56, Madrid", "Hemos corregido la licencia");

        assertEquals(Bar.Status.PENDING, bar.getStatus());
    }

    @Test
    void borrarUnBarEliminaTodoLoQueDependeDeEl() {
        bar.setPhotoFileIds(new ArrayList<>(List.of("foto1", "foto2")));
        bar.setMenuFileIds(new ArrayList<>(List.of("carta1")));
        bar.setLicenseDocFileId("licencia1");
        when(barRepository.findById("b1")).thenReturn(Optional.of(bar));

        barService.deleteBar("b1");

        verify(barRepository).delete(bar);
        verify(broadcastRepository).deleteByBarId("b1");
        verify(favoriteRepository).deleteByBarId("b1");
        verify(reviewRepository).deleteByBarId("b1");
        verify(imageService).delete("foto1");
        verify(imageService).delete("foto2");
        verify(imageService).delete("carta1");
        verify(licenseDocService).delete("licencia1");
    }

    @Test
    void unBarPendienteNoSeVePorSuId() {
        bar.setStatus(Bar.Status.PENDING);
        when(barRepository.findById("b1")).thenReturn(Optional.of(bar));

        ApiException ex = assertThrows(ApiException.class, () -> barService.getById("b1"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void unBarAprobadoSeVePorSuIdConSuValoracionMedia() {
        bar.setStatus(Bar.Status.APPROVED);
        when(barRepository.findById("b1")).thenReturn(Optional.of(bar));
        when(reviewRepository.findByBarIdOrderByCreatedAtDesc("b1")).thenReturn(List.of(review(5, 4, 3)));

        BarResponse response = barService.getById("b1");

        assertEquals("b1", response.id());
        assertEquals(4.0, response.averageRating());
    }

    @Test
    void deVariosIdsSoloSeDevuelvenLosBaresAprobadosConSuValoracion() {
        bar.setStatus(Bar.Status.APPROVED);
        Bar pendiente = Bar.builder().id("b2").status(Bar.Status.PENDING).build();
        when(barRepository.findAllById(List.of("b1", "b2"))).thenReturn(List.of(bar, pendiente));
        when(reviewRepository.findByBarIdOrderByCreatedAtDesc("b1")).thenReturn(List.of(review(5, 4, 3)));

        List<BarResponse> result = barService.findApprovedByIds(List.of("b1", "b2"));

        assertEquals(List.of("b1"), result.stream().map(BarResponse::id).toList());
        assertEquals(4.0, result.getFirst().averageRating());
    }

    private void save(String name, String address, String description) {
        barService.createOrUpdateForUser("owner", new BarUpsertRequest(name, description, address, null));
    }

    private static Review review(int atmosphere, int food, int price) {
        return Review.builder()
                .ratingAtmosphere(atmosphere)
                .ratingFood(food)
                .ratingPrice(price)
                .build();
    }
}
