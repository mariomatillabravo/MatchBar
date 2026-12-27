package com.matchbar.service;

import com.matchbar.dto.request.BarAdminUpdateRequest;
import com.matchbar.dto.request.BarUpsertRequest;
import com.matchbar.dto.response.BarAdminResponse;
import com.matchbar.dto.response.BarResponse;
import com.matchbar.dto.response.PendingBarResponse;
import com.matchbar.entity.Bar;
import com.matchbar.entity.User;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.BarRepository;
import com.matchbar.repository.BroadcastRepository;
import com.matchbar.repository.FavoriteRepository;
import com.matchbar.repository.ReviewRepository;
import com.matchbar.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.NearQuery;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class BarService {

    private final BarRepository barRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final BroadcastRepository broadcastRepository;
    private final MongoTemplate mongoTemplate;
    private final GeocodingService geocodingService;
    private final ImageService imageService;
    private final LicenseDocService licenseDocService;
    private final FavoriteRepository favoriteRepository;

    public BarResponse createOrUpdateForUser(String userId, BarUpsertRequest req) {
        User user = userRepository
                .findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        if (user.getRole() != User.Role.BAR) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Solo usuarios con rol BAR pueden tener ficha de bar");
        }
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseGet(() -> Bar.builder().userId(userId).build());
        boolean nameChanged = !sameText(bar.getName(), req.name());
        boolean addressChanged = !sameText(bar.getAddress(), req.address());

        // El admin aprobó un nombre y una dirección concretos: si cambian, el bar
        // vuelve a revisión. Un bar rechazado que edita su ficha se reenvía.
        if (bar.getStatus() == Bar.Status.REJECTED
                || (bar.getStatus() == Bar.Status.APPROVED && (nameChanged || addressChanged))) {
            bar.setStatus(Bar.Status.PENDING);
        }

        bar.setName(req.name());
        bar.setDescription(req.description());

        // El dueño solo escribe la dirección; aquí la geocodificamos a lat/lng.
        // Solo llamamos a Nominatim si la dirección es nueva o ha cambiado, para
        // evitar peticiones innecesarias al guardar otros campos.
        boolean needsGeocoding = bar.getLocation() == null || addressChanged;
        bar.setAddress(req.address());
        if (needsGeocoding) {
            applyGeocodedLocation(bar, req.address());
        }

        if (req.ownerPhone() != null) bar.setOwnerPhone(req.ownerPhone());
        bar = barRepository.save(bar);
        return BarResponse.from(bar, null, computeAverage(bar.getId()));
    }

    /** Igualdad ignorando espacios exteriores y mayúsculas ("calle mayor 1" == "Calle Mayor 1 "). */
    private static boolean sameText(String current, String updated) {
        String a = current == null ? "" : current.trim();
        String b = updated == null ? "" : updated.trim();
        return a.equalsIgnoreCase(b);
    }

    /** Resuelve la dirección a coordenadas y las vuelca en la entidad (lat, lng y punto geoespacial). */
    private void applyGeocodedLocation(Bar bar, String address) {
        GeocodingService.Coordinates coords = geocodingService.geocode(address);
        bar.setLatitude(BigDecimal.valueOf(coords.latitude()));
        bar.setLongitude(BigDecimal.valueOf(coords.longitude()));
        bar.setLocation(new GeoJsonPoint(coords.longitude(), coords.latitude()));
    }

    /**
     * Solo las fotos y la carta de los bares son públicas; cualquier otra
     * imagen de GridFS (p. ej. las adjuntas a incidencias) no se sirve por
     * el endpoint público aunque se conozca su id.
     */
    public boolean isPublicBarImage(String fileId) {
        return barRepository.existsByImageFileId(fileId);
    }

    /**
     * Ficha pública de un bar. Solo existen para el público los bares
     * aprobados; el dueño y el admin ven los suyos por /api/bars/me y
     * /api/admin/bars/{id}.
     */
    public BarResponse getById(String id) {
        Bar bar = barRepository
                .findById(id)
                .filter(BarService::isApproved)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado"));
        return BarResponse.from(bar, null, computeAverage(bar.getId()));
    }

    /** Los bares aprobados de entre los indicados (p. ej. los favoritos de un usuario), con su valoración media. */
    public List<BarResponse> findApprovedByIds(Collection<String> ids) {
        return barRepository.findAllById(ids).stream()
                .filter(BarService::isApproved)
                .map(b -> BarResponse.from(b, null, computeAverage(b.getId())))
                .toList();
    }

    private static boolean isApproved(Bar bar) {
        return bar.getStatus() == Bar.Status.APPROVED;
    }

    public BarResponse getMine(String userId) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Aún no has creado tu ficha de bar"));
        return BarResponse.from(bar, null, computeAverage(bar.getId()));
    }

    public List<BarResponse> findNearby(Double lat, Double lng, String matchId, Integer radiusMeters) {
        int r = radiusMeters != null ? radiusMeters : 5000;

        Criteria criteria = Criteria.where("status").is(Bar.Status.APPROVED);

        if (matchId != null) {
            Set<String> barIds = broadcastRepository.findByMatchId(matchId).stream()
                    .map(b -> b.getBarId())
                    .collect(Collectors.toSet());
            if (barIds.isEmpty()) return List.of();
            criteria = criteria.and("_id").in(barIds);
        }

        NearQuery nearQuery = NearQuery.near(new Point(lng, lat))
                .spherical(true)
                .maxDistance(new Distance(r / 1000.0, Metrics.KILOMETERS))
                .query(new org.springframework.data.mongodb.core.query.Query(criteria));

        return mongoTemplate.geoNear(nearQuery, Bar.class).getContent().stream()
                .map(gr -> BarResponse.from(
                        gr.getContent(),
                        gr.getDistance().getValue() * 1000.0,
                        computeAverage(gr.getContent().getId())))
                .collect(Collectors.toList());
    }

    public List<BarResponse> findAllApproved() {
        return barRepository.findByStatus(Bar.Status.APPROVED).stream()
                .map(b -> BarResponse.from(b, null, computeAverage(b.getId())))
                .collect(Collectors.toList());
    }

    public java.util.Map<String, Long> getStatusStats() {
        return java.util.Map.of(
                "pending", barRepository.countByStatus(Bar.Status.PENDING),
                "approved", barRepository.countByStatus(Bar.Status.APPROVED),
                "rejected", barRepository.countByStatus(Bar.Status.REJECTED));
    }

    public List<PendingBarResponse> listPending() {
        List<Bar> bars = barRepository.findByStatus(Bar.Status.PENDING);
        Set<String> ownerIds = bars.stream().map(Bar::getUserId).collect(Collectors.toSet());
        Map<String, User> ownersById =
                userRepository.findAllById(ownerIds).stream().collect(Collectors.toMap(User::getId, u -> u));
        return bars.stream()
                .map(b -> {
                    User owner = ownersById.get(b.getUserId());
                    String licenseUrl =
                            b.getLicenseDocFileId() != null ? "/api/admin/bars/" + b.getId() + "/license" : null;
                    List<String> photos = (b.getPhotoFileIds() == null)
                            ? List.of()
                            : b.getPhotoFileIds().stream()
                                    .map(id -> IMG_PATH + id)
                                    .toList();
                    List<String> menus = (b.getMenuFileIds() == null)
                            ? List.of()
                            : b.getMenuFileIds().stream()
                                    .map(id -> IMG_PATH + id)
                                    .toList();
                    return new PendingBarResponse(
                            b.getId(),
                            b.getName(),
                            b.getDescription(),
                            b.getAddress(),
                            owner != null ? owner.getName() : null,
                            owner != null ? owner.getEmail() : null,
                            b.getOwnerPhone(),
                            b.getLicenseDocFilename(),
                            licenseUrl,
                            photos,
                            menus);
                })
                .collect(Collectors.toList());
    }

    private static final int MAX_PHOTOS = 8;

    public BarResponse addPhoto(String userId, MultipartFile file) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Aún no has creado tu ficha de bar"));
        if (bar.getPhotoFileIds() == null) bar.setPhotoFileIds(new java.util.ArrayList<>());
        if (bar.getPhotoFileIds().size() >= MAX_PHOTOS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Máximo " + MAX_PHOTOS + " fotos por bar");
        }
        String fileId = imageService.store(file);
        bar.getPhotoFileIds().add(fileId);
        bar = barRepository.save(bar);
        return BarResponse.from(bar, null, computeAverage(bar.getId()));
    }

    public BarResponse removePhoto(String userId, String fileId) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Aún no has creado tu ficha de bar"));
        if (bar.getPhotoFileIds() != null && bar.getPhotoFileIds().remove(fileId)) {
            imageService.delete(fileId);
            bar = barRepository.save(bar);
        }
        return BarResponse.from(bar, null, computeAverage(bar.getId()));
    }

    private static final int MAX_MENU_PHOTOS = 8;

    public BarResponse addMenuPhoto(String userId, MultipartFile file) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Aún no has creado tu ficha de bar"));
        if (bar.getMenuFileIds() == null) bar.setMenuFileIds(new java.util.ArrayList<>());
        if (bar.getMenuFileIds().size() >= MAX_MENU_PHOTOS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Máximo " + MAX_MENU_PHOTOS + " fotos en la carta");
        }
        bar.getMenuFileIds().add(imageService.store(file));
        bar = barRepository.save(bar);
        return BarResponse.from(bar, null, computeAverage(bar.getId()));
    }

    public BarResponse removeMenuPhoto(String userId, String fileId) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Aún no has creado tu ficha de bar"));
        if (bar.getMenuFileIds() != null && bar.getMenuFileIds().remove(fileId)) {
            imageService.delete(fileId);
            bar = barRepository.save(bar);
        }
        return BarResponse.from(bar, null, computeAverage(bar.getId()));
    }

    public String replaceLicense(String userId, MultipartFile file) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Aún no has creado tu ficha de bar"));
        if (bar.getLicenseDocFileId() != null) {
            licenseDocService.delete(bar.getLicenseDocFileId());
        }
        String fileId = licenseDocService.store(file);
        bar.setLicenseDocFileId(fileId);
        bar.setLicenseDocFilename(file.getOriginalFilename());
        barRepository.save(bar);
        return file.getOriginalFilename();
    }

    public List<BarAdminResponse> listAll() {
        List<Bar> bars = barRepository.findByStatus(Bar.Status.APPROVED);
        bars.sort(java.util.Comparator.comparing(
                Bar::getCreatedAt, java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        Set<String> ownerIds = bars.stream().map(Bar::getUserId).collect(Collectors.toSet());
        Map<String, User> ownersById =
                userRepository.findAllById(ownerIds).stream().collect(Collectors.toMap(User::getId, u -> u));
        return bars.stream()
                .map(b -> toAdminResponse(b, ownersById.get(b.getUserId())))
                .collect(Collectors.toList());
    }

    public BarAdminResponse getAdminDetail(String barId) {
        Bar bar = barRepository
                .findById(barId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado"));
        User owner = bar.getUserId() != null
                ? userRepository.findById(bar.getUserId()).orElse(null)
                : null;
        return toAdminResponse(bar, owner);
    }

    public BarAdminResponse adminUpdate(String barId, BarAdminUpdateRequest req) {
        Bar bar = barRepository
                .findById(barId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado"));
        bar.setName(req.name());
        bar.setDescription(req.description());

        // El admin tampoco teclea coordenadas: solo edita la dirección y la
        // re-geocodificamos si ha cambiado (o si el bar aún no tenía ubicación).
        boolean needsGeocoding = bar.getLocation() == null
                || !req.address()
                        .trim()
                        .equalsIgnoreCase(
                                bar.getAddress() == null ? "" : bar.getAddress().trim());
        bar.setAddress(req.address());
        if (needsGeocoding) {
            applyGeocodedLocation(bar, req.address());
        }

        bar.setOwnerPhone(req.ownerPhone());
        bar = barRepository.save(bar);
        User owner = bar.getUserId() != null
                ? userRepository.findById(bar.getUserId()).orElse(null)
                : null;
        return toAdminResponse(bar, owner);
    }

    public BarAdminResponse adminRemovePhoto(String barId, String fileId) {
        Bar bar = barRepository
                .findById(barId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado"));
        if (bar.getPhotoFileIds() != null && bar.getPhotoFileIds().remove(fileId)) {
            imageService.delete(fileId);
            bar = barRepository.save(bar);
        }
        User owner = bar.getUserId() != null
                ? userRepository.findById(bar.getUserId()).orElse(null)
                : null;
        return toAdminResponse(bar, owner);
    }

    public BarAdminResponse adminRemoveMenu(String barId, String fileId) {
        Bar bar = barRepository
                .findById(barId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado"));
        if (bar.getMenuFileIds() != null && bar.getMenuFileIds().remove(fileId)) {
            imageService.delete(fileId);
            bar = barRepository.save(bar);
        }
        User owner = bar.getUserId() != null
                ? userRepository.findById(bar.getUserId()).orElse(null)
                : null;
        return toAdminResponse(bar, owner);
    }

    public void deleteBar(String barId) {
        Bar bar = barRepository
                .findById(barId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado"));
        deleteWithDependents(bar);
    }

    /**
     * Borra el bar y todo lo que cuelga de él: emisiones, favoritos, reseñas,
     * fotos, carta y licencia. El bar se borra primero: si algo falla a mitad,
     * lo que queda son restos invisibles, no un bar publicado con datos rotos.
     */
    public void deleteWithDependents(Bar bar) {
        barRepository.delete(bar);
        broadcastRepository.deleteByBarId(bar.getId());
        favoriteRepository.deleteByBarId(bar.getId());
        reviewRepository.deleteByBarId(bar.getId());
        if (bar.getPhotoFileIds() != null) bar.getPhotoFileIds().forEach(imageService::delete);
        if (bar.getMenuFileIds() != null) bar.getMenuFileIds().forEach(imageService::delete);
        licenseDocService.delete(bar.getLicenseDocFileId());
    }

    public record LicenseFile(GridFsResource resource, String filename) {}

    public LicenseFile loadLicense(String barId) {
        Bar bar = barRepository
                .findById(barId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado"));
        if (bar.getLicenseDocFileId() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Este bar no tiene licencia adjunta");
        }
        String filename = bar.getLicenseDocFilename() != null ? bar.getLicenseDocFilename() : "licencia.pdf";
        return new LicenseFile(licenseDocService.load(bar.getLicenseDocFileId()), filename);
    }

    private static final String IMG_PATH = "/api/bars/images/";

    private BarAdminResponse toAdminResponse(Bar b, User owner) {
        List<String> photos = (b.getPhotoFileIds() == null)
                ? List.of()
                : b.getPhotoFileIds().stream().map(id -> IMG_PATH + id).toList();
        List<String> menus = (b.getMenuFileIds() == null)
                ? List.of()
                : b.getMenuFileIds().stream().map(id -> IMG_PATH + id).toList();
        String licenseUrl = b.getLicenseDocFileId() != null ? "/api/admin/bars/" + b.getId() + "/license" : null;
        return new BarAdminResponse(
                b.getId(),
                b.getUserId(),
                b.getName(),
                b.getDescription(),
                b.getAddress(),
                b.getLatitude(),
                b.getLongitude(),
                b.getOwnerPhone(),
                photos,
                menus,
                b.getLicenseDocFilename(),
                licenseUrl,
                b.getStatus(),
                owner != null ? owner.getName() : null,
                owner != null ? owner.getEmail() : null,
                computeAverage(b.getId()),
                b.getCreatedAt());
    }

    public BarResponse setStatus(String barId, Bar.Status status) {
        Bar bar = barRepository
                .findById(barId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bar no encontrado"));
        bar.setStatus(status);
        return BarResponse.from(barRepository.save(bar), null, computeAverage(bar.getId()));
    }

    private Double computeAverage(String barId) {
        var reviews = reviewRepository.findByBarIdOrderByCreatedAtDesc(barId);
        if (reviews.isEmpty()) return null;
        double sum = reviews.stream()
                .mapToDouble(r -> (r.getRatingAtmosphere() + r.getRatingFood() + r.getRatingPrice()) / 3.0)
                .sum();
        return Math.round((sum / reviews.size()) * 10) / 10.0;
    }
}
