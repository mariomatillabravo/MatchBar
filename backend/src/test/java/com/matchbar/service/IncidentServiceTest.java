package com.matchbar.service;

import static com.matchbar.service.IncidentService.MAX_MESSAGE_LENGTH;
import static com.matchbar.service.IncidentService.MAX_PHOTOS;
import static com.matchbar.service.IncidentService.MAX_SUBJECT_LENGTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.matchbar.entity.Incident;
import com.matchbar.entity.User;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.IncidentRepository;
import com.matchbar.repository.UserRepository;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class IncidentServiceTest {

    private final IncidentRepository incidentRepository = mock(IncidentRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ImageService imageService = mock(ImageService.class);
    private final IncidentService service = new IncidentService(incidentRepository, userRepository, imageService);

    private final Incident incident =
            Incident.builder().id("i1").photoFileIds(List.of("f1")).build();

    @Test
    void cargaUnaFotoQuePerteneceALaIncidencia() {
        GridFsResource resource = mock(GridFsResource.class);
        when(incidentRepository.findById("i1")).thenReturn(Optional.of(incident));
        when(imageService.load("f1")).thenReturn(resource);

        assertSame(resource, service.loadPhoto("i1", "f1"));
    }

    @Test
    void borrarUnaIncidenciaBorraTambienSusFotos() {
        when(incidentRepository.findById("i1")).thenReturn(Optional.of(incident));

        service.delete("i1");

        verify(incidentRepository).delete(incident);
        verify(imageService).delete("f1");
    }

    @Test
    void noSirveUnaFotoDeOtraIncidenciaAunqueSeConozcaSuId() {
        when(incidentRepository.findById("i1")).thenReturn(Optional.of(incident));

        ApiException ex = assertThrows(ApiException.class, () -> service.loadPhoto("i1", "f-de-otra"));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        verify(imageService, never()).load(any());
    }

    @Test
    void unAsuntoDemasiadoLargoSeRechazaSinGuardarNada() {
        String subject = "a".repeat(MAX_SUBJECT_LENGTH + 1);

        ApiException ex = assertThrows(
                ApiException.class, () -> service.create("mario@test.com", subject, "Descripción", List.of(photo())));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(imageService, never()).store(any());
        verify(incidentRepository, never()).save(any());
    }

    @Test
    void unaDescripcionDemasiadoLargaSeRechaza() {
        String message = "a".repeat(MAX_MESSAGE_LENGTH + 1);

        ApiException ex =
                assertThrows(ApiException.class, () -> service.create("mario@test.com", "Asunto", message, null));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(incidentRepository, never()).save(any());
    }

    @Test
    void conMasFotosDeLasPermitidasNoSeSubeNinguna() {
        List<MultipartFile> photos = Collections.nCopies(MAX_PHOTOS + 1, photo());

        ApiException ex = assertThrows(
                ApiException.class, () -> service.create("mario@test.com", "Asunto", "Descripción", photos));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(imageService, never()).store(any());
        verify(incidentRepository, never()).save(any());
    }

    @Test
    void justoEnLosLimitesSeGuardaLaIncidenciaConSusFotos() {
        when(userRepository.findByEmail("mario@test.com"))
                .thenReturn(Optional.of(User.builder()
                        .id("u1")
                        .email("mario@test.com")
                        .name("Mario")
                        .role(User.Role.USER)
                        .build()));
        when(imageService.store(any())).thenReturn("foto");
        when(incidentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.create(
                "mario@test.com",
                "a".repeat(MAX_SUBJECT_LENGTH),
                "b".repeat(MAX_MESSAGE_LENGTH),
                Collections.nCopies(MAX_PHOTOS, photo()));

        verify(imageService, times(MAX_PHOTOS)).store(any());
        verify(incidentRepository).save(any());
    }

    private static MultipartFile photo() {
        return new MockMultipartFile("photos", "foto.jpg", "image/jpeg", new byte[] {1, 2, 3});
    }
}
