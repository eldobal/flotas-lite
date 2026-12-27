package cl.baldovinos.flotas.vehicles;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import java.time.Instant;

/** Una fila de la tabla vehicles. */
@Entity
@Table(name = "vehicles")
// Solo se escriben las columnas modificadas: guardar un vehículo no pisa su última posición.
@DynamicUpdate
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String plate;
    private String name;
    private String deviceKeyHash;
    private double speedLimitKmh;
    private boolean active = true;
    private Instant reactivatedAt; // vacío si nunca estuvo desactivado

    // Vacíos hasta que el GPS envíe su primera lectura (etapa 4).
    private Double lastLat;
    private Double lastLng;
    private Double lastSpeedKmh;
    private Double lastHeading;
    private Instant lastRecordedAt;

    private Instant createdAt = Instant.now();

    protected Vehicle() {
        // JPA necesita un constructor vacío.
    }

    public Vehicle(String plate, String name, double speedLimitKmh, String deviceKeyHash) {
        this.plate = plate;
        this.name = name;
        this.speedLimitKmh = speedLimitKmh;
        this.deviceKeyHash = deviceKeyHash;
    }

    public void update(String plate, String name, double speedLimitKmh, boolean active) {
        this.plate = plate;
        this.name = name;
        this.speedLimitKmh = speedLimitKmh;
        if (active && !this.active) {
            reactivatedAt = Instant.now();
        }
        this.active = active;
    }

    public void deactivate() {
        this.active = false;
    }

    /** La clave anterior deja de servir: el GPS que la tenga queda rechazado. */
    public void changeDeviceKeyHash(String deviceKeyHash) {
        this.deviceKeyHash = deviceKeyHash;
    }

    public Long getId() { return id; }
    public String getPlate() { return plate; }
    public String getName() { return name; }
    public double getSpeedLimitKmh() { return speedLimitKmh; }
    public boolean isActive() { return active; }
    public Instant getReactivatedAt() { return reactivatedAt; }
    public Double getLastLat() { return lastLat; }
    public Double getLastLng() { return lastLng; }
    public Double getLastSpeedKmh() { return lastSpeedKmh; }
    public Double getLastHeading() { return lastHeading; }
    public Instant getLastRecordedAt() { return lastRecordedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
