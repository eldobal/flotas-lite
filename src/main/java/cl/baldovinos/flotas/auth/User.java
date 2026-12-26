package cl.baldovinos.flotas.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.DynamicUpdate;

/** Una persona que usa la app. La tabla users ya existe desde la etapa 1. */
@Entity
@Table(name = "users")
// Solo se escriben las columnas modificadas: editar el rol no pisa un cambio de clave simultáneo.
@DynamicUpdate
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;
    private String passwordHash;
    private String name;
    @Enumerated(EnumType.STRING)
    private Role role;
    private Long vehicleId;
    private boolean active = true;
    private int tokenVersion;
    private Instant createdAt = Instant.now();

    protected User() {
        // JPA necesita un constructor vacío.
    }

    public User(String email, String passwordHash, String name, Role role) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.name = name;
        this.role = role;
    }

    /** Anula todos los tokens emitidos antes: llevan la versión anterior. */
    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.tokenVersion++;
    }

    /** Desactivar también anula los tokens: si no, al reactivar la cuenta volverían a servir. */
    public void update(String name, Role role, Long vehicleId, boolean active) {
        if (this.active && !active) {
            this.tokenVersion++;
        }
        this.name = name;
        this.role = role;
        this.vehicleId = vehicleId;
        this.active = active;
    }

    /** Si un token emitido con esa versión todavía sirve. */
    public boolean aceptaVersion(long version) {
        return active && tokenVersion == version;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getName() { return name; }
    public Role getRole() { return role; }
    public Long getVehicleId() { return vehicleId; }
    public boolean isActive() { return active; }
    public int getTokenVersion() { return tokenVersion; }
}
