package com.matchbar.repository;

import com.matchbar.entity.Favorite;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface FavoriteRepository extends MongoRepository<Favorite, String> {
    List<Favorite> findByUserId(String userId);

    boolean existsByUserIdAndBarId(String userId, String barId);

    void deleteByBarId(String barId);

    void deleteByUserId(String userId);

    void deleteByUserIdAndBarId(String userId, String barId);
}
