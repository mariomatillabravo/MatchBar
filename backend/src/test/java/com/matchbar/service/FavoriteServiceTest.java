package com.matchbar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.matchbar.dto.response.BarResponse;
import com.matchbar.entity.Bar;
import com.matchbar.entity.Favorite;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.BarRepository;
import com.matchbar.repository.FavoriteRepository;
import com.matchbar.repository.UserRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class FavoriteServiceTest {

    private final FavoriteRepository favoriteRepository = mock(FavoriteRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final BarRepository barRepository = mock(BarRepository.class);
    private final BarService barService = mock(BarService.class);
    private final FavoriteService service =
            new FavoriteService(favoriteRepository, userRepository, barRepository, barService);

    @Test
    void noSePuedeGuardarComoFavoritoUnBarQueNoEstaAprobado() {
        when(userRepository.existsById("u1")).thenReturn(true);
        when(barRepository.existsByIdAndStatus("b1", Bar.Status.APPROVED)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> service.add("u1", "b1"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        verify(favoriteRepository, never()).save(any());
    }

    @Test
    void losFavoritosSeListanConLaVisibilidadYLaValoracionDeBarService() {
        when(favoriteRepository.findByUserId("u1"))
                .thenReturn(List.of(
                        Favorite.builder().userId("u1").barId("b1").build(),
                        Favorite.builder().userId("u1").barId("b2").build()));
        List<BarResponse> aprobados = List.of(BarResponse.from(
                Bar.builder().id("b1").status(Bar.Status.APPROVED).build(), null, 4.5));
        when(barService.findApprovedByIds(List.of("b1", "b2"))).thenReturn(aprobados);

        assertSame(aprobados, service.listByUser("u1"));
    }
}
