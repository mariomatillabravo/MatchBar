package com.matchbar.repository;

import com.matchbar.entity.Bar;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

public interface BarRepository extends MongoRepository<Bar, String> {
    Optional<Bar> findByUserId(String userId);

    List<Bar> findByStatus(Bar.Status status);

    long countByStatus(Bar.Status status);

    boolean existsByIdAndStatus(String id, Bar.Status status);

    /** True si la imagen es una foto o una página de la carta de algún bar. */
    @Query(value = "{ '$or': [ { 'photoFileIds': ?0 }, { 'menuFileIds': ?0 } ] }", exists = true)
    boolean existsByImageFileId(String fileId);

    // ----- Cola de direcciones por buscar (ver BarLocationService) -----

    Optional<Bar> findFirstByLocationStatusOrderByLocationRequestedAtAsc(Bar.LocationStatus status);

    /** Sitúa el bar, salvo que su dirección haya cambiado mientras se buscaba: entonces sigue en la cola. */
    @Query("{ '_id': ?0, 'address': ?1 }")
    @Update("{ '$set': { 'locationStatus': 'FOUND', 'latitude': ?2, 'longitude': ?3, 'location': ?4 } }")
    void markLocated(String id, String address, BigDecimal latitude, BigDecimal longitude, GeoJsonPoint location);

    /** Como {@link #markLocated}, cuando la dirección no se encuentra. Conserva el punto anterior. */
    @Query("{ '_id': ?0, 'address': ?1 }")
    @Update("{ '$set': { 'locationStatus': 'NOT_FOUND' } }")
    void markAddressNotFound(String id, String address);

    @Query("{ '_id': ?0 }")
    @Update("{ '$set': { 'locationRequestedAt': ?1 } }")
    void updateLocationRequestedAt(String id, Instant requestedAt);

    /** Bares guardados antes de que existiera el estado: situados si ya tenían su punto. Devuelve cuántos eran. */
    @Query("{ 'locationStatus': { '$exists': false } }")
    @Update(pipeline = "{ '$set': { 'locationStatus': { '$cond': ['$location', 'FOUND', 'PENDING'] } } }")
    long fillMissingLocationStatus();

    // ----- Ficheros -----
    // Subir uno tarda, y guardar después el bar entero desharía lo que se haya escrito
    // entretanto (al registrarse, sus coordenadas): se escribe solo lo que cambia.

    @Query("{ '_id': ?0 }")
    @Update("{ '$push': { 'photoFileIds': ?1 } }")
    void addPhoto(String id, String fileId);

    @Query("{ '_id': ?0 }")
    @Update("{ '$push': { 'menuFileIds': ?1 } }")
    void addMenuPhoto(String id, String fileId);

    @Query("{ '_id': ?0 }")
    @Update("{ '$set': { 'licenseDocFileId': ?1, 'licenseDocFilename': ?2 } }")
    void updateLicense(String id, String fileId, String filename);
}
