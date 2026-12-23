package cl.baldovinos.flotas.vehicles;

import java.time.Instant;

/** Lo que la API devuelve. No incluye la clave del GPS ni su hash. */
public record VehicleResponse(
        Long id,
        String plate,
        String name,
        double speedLimitKmh,
        boolean active,
        LastPosition lastPosition,
        Instant createdAt) {

    public record LastPosition(double lat, double lng, Double speedKmh, Double heading, Instant recordedAt) {
    }

    static VehicleResponse from(Vehicle v) {
        var last = v.getLastLat() == null || v.getLastLng() == null ? null
                : new LastPosition(v.getLastLat(), v.getLastLng(), v.getLastSpeedKmh(),
                        v.getLastHeading(), v.getLastRecordedAt());
        return new VehicleResponse(v.getId(), v.getPlate(), v.getName(), v.getSpeedLimitKmh(),
                v.isActive(), last, v.getCreatedAt());
    }

    /** Respuesta del alta: es la única vez que viaja la clave. */
    public record Created(VehicleResponse vehicle, String deviceKey) {
    }
}
