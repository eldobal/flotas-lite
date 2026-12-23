package cl.baldovinos.flotas.geofences;

import java.time.Instant;

/** Un vehículo cruzó el borde de una geocerca. Lo escucha AlertService. */
public record GeofenceTransitionEvent(Type type, long vehicleId, long geofenceId, double lat, double lng,
        Instant recordedAt) {

    public enum Type { ENTER, EXIT }
}
