package cl.baldovinos.flotas.telemetry;

import java.time.Instant;

public final class TelemetryResponses {

    /** Respuesta del POST: el id de la lectura guardada, o de la original si era repetida. */
    public record Saved(long id) {
    }

    /** Respuesta del lote: cuántas lecturas nuevas se guardaron. Las repetidas no cuentan. */
    public record SavedBatch(int saved) {
    }

    /** Una lectura del historial. */
    public record PositionView(long id, double lat, double lng, double speedKmh, double heading, Instant recordedAt) {

        static PositionView from(Position p) {
            return new PositionView(p.getId(), p.getLat(), p.getLng(), p.getSpeedKmh(), p.getHeading(),
                    p.getRecordedAt());
        }
    }

    private TelemetryResponses() {
    }
}
