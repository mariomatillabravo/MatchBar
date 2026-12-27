package com.matchbar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.matchbar.dto.request.ReviewRequest;
import com.matchbar.dto.response.ReviewResponse;
import com.matchbar.entity.Bar;
import com.matchbar.entity.User;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.BarRepository;
import com.matchbar.repository.ReviewRepository;
import com.matchbar.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ReviewServiceTest {

    private final ReviewRepository reviewRepository = mock(ReviewRepository.class);
    private final BarRepository barRepository = mock(BarRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ReviewService service = new ReviewService(reviewRepository, barRepository, userRepository);

    private final ReviewRequest request = new ReviewRequest(5, 4, 3, "Buen ambiente");

    @BeforeEach
    void setUp() {
        when(userRepository.findById("u1"))
                .thenReturn(Optional.of(User.builder()
                        .id("u1")
                        .name("Mario")
                        .role(User.Role.USER)
                        .build()));
    }

    @Test
    void noSePuedeValorarUnBarQueNoEstaAprobado() {
        when(barRepository.existsByIdAndStatus("b1", Bar.Status.APPROVED)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> service.addReview("u1", "b1", request));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void seValoraUnBarAprobado() {
        when(barRepository.existsByIdAndStatus("b1", Bar.Status.APPROVED)).thenReturn(true);
        when(reviewRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ReviewResponse response = service.addReview("u1", "b1", request);

        assertEquals("Mario", response.userName());
        assertEquals(4.0, response.average());
    }
}
