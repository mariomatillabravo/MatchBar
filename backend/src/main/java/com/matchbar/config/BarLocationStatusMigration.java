package com.matchbar.config;

import com.matchbar.repository.BarRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Rellena el estado de la ubicación de los bares guardados antes de que
 * existiera; sin él no se podrían aprobar. Es idempotente: en cada arranque
 * solo toca los que aún no lo tienen.
 */
@Slf4j
@Component
@Order(0)
@RequiredArgsConstructor
public class BarLocationStatusMigration implements ApplicationRunner {

    private final BarRepository barRepository;

    @Override
    public void run(ApplicationArguments args) {
        long updated = barRepository.fillMissingLocationStatus();
        if (updated > 0) log.info("[BarLocationStatus] Estado de la ubicación rellenado en {} bares", updated);
    }
}
