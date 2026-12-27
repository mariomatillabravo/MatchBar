package com.matchbar.repository;

import com.matchbar.entity.Review;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ReviewRepository extends MongoRepository<Review, String> {
    List<Review> findByBarIdOrderByCreatedAtDesc(String barId);

    List<Review> findByUserIdOrderByCreatedAtDesc(String userId);

    boolean existsByUserIdAndBarId(String userId, String barId);

    void deleteByBarId(String barId);

    void deleteByUserId(String userId);
}
