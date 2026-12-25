package cl.baldovinos.flotas.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Una fila de refresh_tokens: un token de una sesión. Se guarda solo su hash. */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long userId;
    private String tokenHash;
    private UUID familyId;
    private int tokenVersion;
    private Instant usedAt;
    private Instant expiresAt;
    private Instant createdAt = Instant.now();

    protected RefreshToken() {
        // JPA necesita un constructor vacío.
    }

    public RefreshToken(long userId, String tokenHash, UUID familyId, int tokenVersion, Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.familyId = familyId;
        this.tokenVersion = tokenVersion;
        this.expiresAt = expiresAt;
    }

    public void markUsed(Instant ahora) {
        this.usedAt = ahora;
    }

    public long getUserId() { return userId; }
    public String getTokenHash() { return tokenHash; }
    public UUID getFamilyId() { return familyId; }
    public int getTokenVersion() { return tokenVersion; }
    public Instant getUsedAt() { return usedAt; }
    public Instant getExpiresAt() { return expiresAt; }
}
