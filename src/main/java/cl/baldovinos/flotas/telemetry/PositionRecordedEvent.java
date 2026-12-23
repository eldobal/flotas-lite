package cl.baldovinos.flotas.telemetry;

import java.time.Instant;

/** Una lectura nueva, ya guardada. Se publica solo si es la más reciente; lo escucha LiveBroadcaster. */
public record PositionRecordedEvent(long vehicleId, String plate, double lat, double lng, double speedKmh,
        double heading, Instant recordedAt) {
}
