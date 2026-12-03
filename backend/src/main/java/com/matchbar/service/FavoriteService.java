package com.matchbar.service;

import com.matchbar.dto.response.BarResponse;
import com.matchbar.entity.Bar;
import com.matchbar.entity.Favorite;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.BarRepository;
import com.matchbar.repository.FavoriteRepository;
import com.matchbar.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final UserRepository userRepository;
    private final BarRepository barRepository;
    private final BarService barService;

    public void add(String userId, String barId) {
        if (favoriteRepository.existsByUserIdAndBarId(userId, barId)) return;
        if (!userRepository.existsById(userId)) throw new ApiException(HttpStatus.NOT_FOUND, "Usuario no encontrado");
        if (!barRepository.existsByIdAndStatus(barId, Bar.Status.APPROVED)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado");
        }
        favoriteRepository.save(Favorite.builder().userId(userId).barId(barId).build());
    }

    public void remove(String userId, String barId) {
        favoriteRepository.deleteByUserIdAndBarId(userId, barId);
    }

    /**
     * Favoritos del usuario con su valoración media. Un bar que ha vuelto a
     * revisión deja de aparecer hasta que se apruebe de nuevo, pero el
     * favorito se conserva.
     */
    public List<BarResponse> listByUser(String userId) {
        List<String> barIds = favoriteRepository.findByUserId(userId).stream()
                .map(Favorite::getBarId)
                .collect(Collectors.toList());
        if (barIds.isEmpty()) return List.of();
        return barService.findApprovedByIds(barIds);
    }
}
