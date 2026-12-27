package com.matchbar.repository;

import com.matchbar.entity.Incident;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface IncidentRepository extends MongoRepository<Incident, String> {
    List<Incident> findAllByOrderByCreatedAtDesc();

    List<Incident> findByStatusOrderByCreatedAtDesc(Incident.Status status);
}
