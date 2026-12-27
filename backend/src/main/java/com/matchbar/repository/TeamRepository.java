package com.matchbar.repository;

import com.matchbar.entity.Team;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface TeamRepository extends MongoRepository<Team, String> {
    List<Team> findByCompetitionId(String competitionId);

    Optional<Team> findByExternalId(String externalId);
}
