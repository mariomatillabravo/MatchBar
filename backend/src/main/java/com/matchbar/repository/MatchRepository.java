package com.matchbar.repository;

import com.matchbar.entity.Match;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface MatchRepository extends MongoRepository<Match, String> {
    Optional<Match> findByExternalId(String externalId);
}
