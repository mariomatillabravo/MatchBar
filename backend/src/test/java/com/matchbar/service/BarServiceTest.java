package com.matchbar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.matchbar.dto.request.BarAdminUpdateRequest;
import com.matchbar.dto.request.BarUpsertRequest;
import com.matchbar.dto.response.BarResponse;
import com.matchbar.dto.response.PendingBarResponse;
import com.matchbar.entity.Bar;
import com.matchbar.entity.Review;
import com.matchbar.entity.User;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.BarRepository;
import com.matchbar.repository.BroadcastRepository;
import com.matchbar.repository.FavoriteRepository;
import com.matchbar.repository.ReviewRepository;
import com.matchbar.repository.UserRepository;
import com.matchbar.security.AddressChangeGuard;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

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
    BarLocationService barLocationService;

    @Mock
    AddressChangeGuard addressChangeGuard;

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
                .latitude(new BigDecimal("40.45"))
                .longitude(new BigDecimal("-3.70"))
                .location(new GeoJsonPoint(-3.70, 40.45))
                .locationStatus(Bar.LocationStatus.FOUND)
                .build();
        when(barRepository.findById("b1")).thenReturn(Optional.of(bar));
        when(barRepository.findByUserId("owner")).thenReturn(Optional.of(bar));
        when(barRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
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
    void alCrearLaFichaSePideSituarlaYNoCuentaComoCambio() {
        when(barRepository.findByUserId("owner")).thenReturn(Optional.empty());

        save("Bar Nuevo", "Plaza Mayor 1, Madrid", null);

        verify(barLocationService).requestLocation(any());
        verify(addressChangeGuard, never()).onAddressChange(any());
    }

    @Test
    void cambiarLaDireccionPideSituarElBarDeNuevo() {
        save("El Rincón del Hincha", "Plaza Mayor 1, Madrid", "Bar de fútbol");

        verify(addressChangeGuard).onAddressChange("owner");
        verify(barLocationService).requestLocation(bar);
        assertEquals("Plaza Mayor 1, Madrid", bar.getAddress());
    }

    @Test
    void guardarOtrosDatosNoVuelveABuscarLaDireccion() {
        save("Bar Nuevo", " calle bravo murillo 56, madrid", "Ahora con terraza");

        verify(barLocationService, never()).requestLocation(any());
        verify(addressChangeGuard, never()).onAddressChange(any());
    }

    @Test
    void conElCupoDeCambiosAgotadoNoSeGuardaNada() {
        doThrow(new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Demasiados cambios"))
                .when(addressChangeGuard)
                .onAddressChange("owner");

        assertThrows(ApiException.class, () -> save("Bar Nuevo", "Plaza Mayor 1, Madrid", "Bar de fútbol"));

        verify(barRepository, never()).save(any());
    }

    @Test
    void siElAdminCorrigeLaDireccionElBarSigueEnSuPuntoHastaTenerElNuevo() {
        bar.setStatus(Bar.Status.APPROVED);
        GeoJsonPoint before = bar.getLocation();

        barService.adminUpdate("b1", new BarAdminUpdateRequest("El Rincón", null, "Plaza Mayor 1, Madrid", null));

        verify(barLocationService).requestLocation(bar);
        assertEquals(Bar.Status.APPROVED, bar.getStatus());
        assertEquals(before, bar.getLocation());
    }

    @Test
    void unBarSituadoSePuedeAprobar() {
        barService.setStatus("b1", Bar.Status.APPROVED);

        assertEquals(Bar.Status.APPROVED, bar.getStatus());
        verify(barRepository).save(bar);
    }

    @ParameterizedTest
    @EnumSource(value = Bar.LocationStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "FOUND")
    void unBarSinSituarNoSePuedeAprobarPeroSiRechazar(Bar.LocationStatus locationStatus) {
        bar.setLocationStatus(locationStatus);

        ApiException ex = assertThrows(ApiException.class, () -> barService.setStatus("b1", Bar.Status.APPROVED));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verify(barRepository, never()).save(any());

        barService.setStatus("b1", Bar.Status.REJECTED);

        assertEquals(Bar.Status.REJECTED, bar.getStatus());
    }

    @Test
    void elAdminVeDondeHaCaidoCadaBarPendiente() {
        when(barRepository.findByStatus(Bar.Status.PENDING)).thenReturn(List.of(bar));

        PendingBarResponse pending = barService.listPending().getFirst();

        assertEquals(new BigDecimal("40.45"), pending.latitude());
        assertEquals(new BigDecimal("-3.70"), pending.longitude());
        assertEquals(Bar.LocationStatus.FOUND, pending.locationStatus());
    }

    @Test
    void subirFicherosNoVuelveAGuardarElBarEntero() {
        MockMultipartFile file = new MockMultipartFile("file", "licencia.pdf", null, new byte[] {1});
        when(imageService.store(file)).thenReturn("foto1", "carta1");
        when(licenseDocService.store(file)).thenReturn("licencia1");

        barService.addPhoto("owner", file);
        barService.addMenuPhoto("owner", file);
        barService.replaceLicense("owner", file);

        // Guardarlo entero devolvería a la cola un bar situado durante la subida.
        verify(barRepository, never()).save(any());
        verify(barRepository).addPhoto("b1", "foto1");
        verify(barRepository).addMenuPhoto("b1", "carta1");
        verify(barRepository).updateLicense("b1", "licencia1", "licencia.pdf");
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
