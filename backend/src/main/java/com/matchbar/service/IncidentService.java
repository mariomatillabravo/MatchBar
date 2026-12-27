package com.matchbar.service;

import com.matchbar.dto.response.IncidentResponse;
import com.matchbar.entity.Incident;
import com.matchbar.entity.User;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.IncidentRepository;
import com.matchbar.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class IncidentService {

    // Límites que también aplica la app (IncidentViewModel). Sin ellos, el
    // tamaño máximo de una petición multipart (20 MB) admitiría un texto enorme.
    static final int MAX_SUBJECT_LENGTH = 120;
    static final int MAX_MESSAGE_LENGTH = 2000;
    static final int MAX_PHOTOS = 5;

    private final IncidentRepository incidentRepository;
    private final UserRepository userRepository;
    private final ImageService imageService;

    public IncidentResponse create(String userEmail, String subject, String message, List<MultipartFile> photos) {
        if (subject == null || subject.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El asunto es obligatorio");
        }
        if (message == null || message.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La descripción es obligatoria");
        }
        String cleanSubject = subject.trim();
        String cleanMessage = message.trim();
        if (cleanSubject.length() > MAX_SUBJECT_LENGTH) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "El asunto no puede superar los " + MAX_SUBJECT_LENGTH + " caracteres");
        }
        if (cleanMessage.length() > MAX_MESSAGE_LENGTH) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "La descripción no puede superar los " + MAX_MESSAGE_LENGTH + " caracteres");
        }
        List<MultipartFile> attached = photos == null
                ? List.of()
                : photos.stream().filter(p -> p != null && !p.isEmpty()).toList();
        if (attached.size() > MAX_PHOTOS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Puedes adjuntar como máximo " + MAX_PHOTOS + " fotos");
        }
        User user = userRepository
                .findByEmail(userEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));

        // Solo se guardan las fotos cuando todo lo demás es válido: así un
        // rechazo no deja ficheros huérfanos en GridFS.
        List<String> photoIds = new ArrayList<>();
        for (MultipartFile photo : attached) {
            photoIds.add(imageService.store(photo));
        }

        Incident incident = Incident.builder()
                .userId(user.getId())
                .senderName(user.getName())
                .senderEmail(user.getEmail())
                .senderType(user.getRole())
                .subject(cleanSubject)
                .message(cleanMessage)
                .photoFileIds(photoIds)
                .build();
        return IncidentResponse.from(incidentRepository.save(incident));
    }

    public List<IncidentResponse> listAll() {
        return incidentRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(IncidentResponse::from)
                .toList();
    }

    /** Foto adjunta a una incidencia (solo para el panel de administración). */
    public GridFsResource loadPhoto(String incidentId, String fileId) {
        Incident incident = incidentRepository
                .findById(incidentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Incidencia no encontrada"));
        if (incident.getPhotoFileIds() == null || !incident.getPhotoFileIds().contains(fileId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Imagen no encontrada");
        }
        return imageService.load(fileId);
    }

    public IncidentResponse resolve(String id) {
        Incident incident = incidentRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Incidencia no encontrada"));
        incident.setStatus(Incident.Status.RESOLVED);
        incident.setResolvedAt(Instant.now());
        return IncidentResponse.from(incidentRepository.save(incident));
    }

    public void delete(String id) {
        Incident incident = incidentRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Incidencia no encontrada"));
        incidentRepository.delete(incident);
        if (incident.getPhotoFileIds() != null) incident.getPhotoFileIds().forEach(imageService::delete);
    }
}
