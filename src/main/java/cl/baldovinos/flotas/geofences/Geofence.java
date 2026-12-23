package cl.baldovinos.flotas.geofences;

import java.time.Instant;

/** Una geocerca, tal como la devuelve la API. No es una entidad JPA: se lee con SQL en GeofenceRepository. */
public record Geofence(
        long id,
        String name,
        GeoPolygon area,
        boolean alertOnEnter,
        boolean alertOnExit,
        boolean active,
        Instant createdAt) {
}
