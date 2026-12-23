package cl.baldovinos.flotas.alerts;

import java.time.Instant;

/** Lo que la API devuelve. acknowledgedAt es null mientras nadie la haya visto. */
public record AlertResponse(
        Long id,
        Alert.Type type,
        long vehicleId,
        Long geofenceId,
        String message,
        double lat,
        double lng,
        Instant createdAt,
        Instant acknowledgedAt) {

    static AlertResponse from(Alert a) {
        return new AlertResponse(a.getId(), a.getType(), a.getVehicleId(), a.getGeofenceId(), a.getMessage(),
                a.getLat(), a.getLng(), a.getCreatedAt(), a.getAcknowledgedAt());
    }
}
