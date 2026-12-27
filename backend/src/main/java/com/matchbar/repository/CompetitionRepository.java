package com.matchbar.repository;

import com.matchbar.entity.Competition;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CompetitionRepository extends MongoRepository<Competition, String> {
    Optional<Competition> findByExternalId(String externalId);
}
