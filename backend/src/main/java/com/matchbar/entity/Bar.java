package com.matchbar.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexed;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "bars")
// La cola de BarLocationService: los bares por situar, empezando por el que más tiempo lleva esperando.
@CompoundIndex(name = "location_queue", def = "{'locationStatus': 1, 'locationRequestedAt': 1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Bar {

    @Id
    private String id;

    /** Dueño de la ficha. Único: cada usuario BAR tiene como mucho un bar, y se busca por él en cada petición del dueño. */
    @Indexed(unique = true)
    private String userId;

    private String name;

    private String description;

    private String address;

    private BigDecimal latitude;

    private BigDecimal longitude;

    @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint location;

    /** Si el punto del mapa es el de la dirección actual. Lo mantiene BarLocationService. */
    @Builder.Default
    private LocationStatus locationStatus = LocationStatus.PENDING;

    /** Turno en la cola de direcciones por buscar. */
    private Instant locationRequestedAt;

    private String ownerPhone;

    private String licenseDocFileId;

    private String licenseDocFilename;

    /** Fotos del establecimiento (ids de ficheros en GridFS). Indexado: el endpoint público de imágenes lo consulta. */
    @Indexed
    @Builder.Default
    private List<String> photoFileIds = new ArrayList<>();

    /** Carta del bar: una o varias imágenes (ids de ficheros en GridFS). */
    @Indexed
    @Builder.Default
    private List<String> menuFileIds = new ArrayList<>();

    /** Indexado: los listados públicos y los del panel filtran y cuentan por estado. */
    @Indexed
    @Builder.Default
    private Status status = Status.PENDING;

    @CreatedDate
    private Instant createdAt;

    public enum Status {
        PENDING,
        APPROVED,
        REJECTED
    }

    /** Mientras no sea FOUND, las coordenadas son las de la dirección anterior, si la hubo. */
    public enum LocationStatus {
        /** La dirección es nueva y aún no se ha buscado. */
        PENDING,
        /** Situado en el mapa. */
        FOUND,
        /** El servicio de mapas no conoce la dirección: hay que corregirla. */
        NOT_FOUND
    }
}
