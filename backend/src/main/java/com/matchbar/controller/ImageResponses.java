package com.matchbar.controller;

import org.springframework.core.io.InputStreamResource;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.time.Duration;

/** Respuesta HTTP para una imagen guardada en GridFS. */
final class ImageResponses {

    /**
     * El contenido de un fichero de GridFS no cambia nunca: una foto nueva es
     * otro fichero con otro id. Por eso clientes (Coil, navegador) y proxies
     * pueden guardar la imagen un año sin volver a pedirla.
     */
    private static final CacheControl PUBLIC_IMMUTABLE =
            CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    private ImageResponses() {}

    /** Imagen pública (fotos y carta de los bares), cacheable por cualquiera. */
    static ResponseEntity<InputStreamResource> publicImage(GridFsResource resource) throws IOException {
        return of(resource, PUBLIC_IMMUTABLE);
    }

    /** Imagen privada (p. ej. adjunta a una incidencia): que no quede en ninguna caché. */
    static ResponseEntity<InputStreamResource> privateImage(GridFsResource resource) throws IOException {
        return of(resource, CacheControl.noStore());
    }

    private static ResponseEntity<InputStreamResource> of(GridFsResource resource, CacheControl cacheControl)
            throws IOException {
        String contentType = resource.getContentType();
        MediaType mediaType = contentType != null ? MediaType.parseMediaType(contentType) : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(cacheControl)
                .body(new InputStreamResource(resource.getInputStream()));
    }
}
