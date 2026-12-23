package cl.baldovinos.flotas.telemetry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Una lectura del GPS. Solo se inserta: el historial no se edita. */
@Entity
@Table(name = "positions")
public class Position {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicle_id")
    private long vehicleId;

    private double lat;
    private double lng;
    private double speedKmh;
    private double heading;
    private Instant recordedAt;

    protected Position() {
        // JPA necesita un constructor vacío.
    }

    public Position(long vehicleId, double lat, double lng, double speedKmh, double heading, Instant recordedAt) {
        this.vehicleId = vehicleId;
        this.lat = lat;
        this.lng = lng;
        this.speedKmh = speedKmh;
        this.heading = heading;
        this.recordedAt = recordedAt;
    }

    public Long getId() { return id; }
    public long getVehicleId() { return vehicleId; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
    public double getSpeedKmh() { return speedKmh; }
    public double getHeading() { return heading; }
    public Instant getRecordedAt() { return recordedAt; }
}
