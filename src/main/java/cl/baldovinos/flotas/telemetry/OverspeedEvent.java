package cl.baldovinos.flotas.telemetry;

import java.time.Instant;

/** Una lectura por encima del límite. Llega una por cada lectura: AlertService decide cada cuánto avisar. */
public record OverspeedEvent(long vehicleId, double speedKmh, double limitKmh, double lat, double lng,
        Instant recordedAt) {
}
