package cl.baldovinos.flotas.alerts;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Una fila de la tabla alerts. Solo cambia una vez: cuando alguien la reconoce. */
@Entity
@Table(name = "alerts")
public class Alert {

    public enum Type { GEOFENCE_ENTER, GEOFENCE_EXIT, OVERSPEED, NO_SIGNAL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private Type type;

    private long vehicleId;
    private Long geofenceId; // vacío en las alertas de velocidad
    private String message;
    private double lat;
    private double lng;
    private Instant occurredAt; // cuándo pasó, según el GPS
    private Instant createdAt = Instant.now(); // cuándo se registró
    private Instant acknowledgedAt;

    protected Alert() {
        // JPA necesita un constructor vacío.
    }

    public Alert(Type type, long vehicleId, Long geofenceId, String message, double lat, double lng,
            Instant occurredAt) {
        this.type = type;
        this.vehicleId = vehicleId;
        this.geofenceId = geofenceId;
        this.message = message;
        this.lat = lat;
        this.lng = lng;
        this.occurredAt = occurredAt;
    }

    /** Repetirlo no cambia la hora original. Devuelve false si ya estaba reconocida. */
    public boolean acknowledge() {
        if (acknowledgedAt != null) {
            return false;
        }
        acknowledgedAt = Instant.now();
        return true;
    }

    public Long getId() { return id; }
    public Type getType() { return type; }
    public long getVehicleId() { return vehicleId; }
    public Long getGeofenceId() { return geofenceId; }
    public String getMessage() { return message; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
}
