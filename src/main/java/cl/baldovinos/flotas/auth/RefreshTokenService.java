package cl.baldovinos.flotas.auth;

import cl.baldovinos.flotas.common.RandomKeys;
import java.time.Instant;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Las sesiones: cada login abre una, cada renovación cambia su token y el logout la cierra. */
@Service
public class RefreshTokenService {

    private final RefreshTokenRepository tokens;
    private final JwtProperties jwt;

    RefreshTokenService(RefreshTokenRepository tokens, JwtProperties jwt) {
        this.tokens = tokens;
        this.jwt = jwt;
    }

    /** Abre una sesión nueva y devuelve su token. */
    @Transactional
    public String crearSesion(long userId) {
        return crear(userId, UUID.randomUUID());
    }

    /**
     * Cambia el token usado por uno nuevo de la misma sesión. Si llega un token ya usado, alguien lo copió:
     * se cierra toda la sesión. El noRollbackFor hace que ese cierre se guarde aunque la respuesta sea un 401.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public Renovacion renovar(String token) {
        var actual = tokens.findForUpdate(RandomKeys.hash(token)).orElseThrow(InvalidRefreshTokenException::new);
        if (actual.getUsedAt() != null) {
            tokens.deleteByFamilyId(actual.getFamilyId());
            throw new InvalidRefreshTokenException();
        }
        var ahora = Instant.now();
        if (!actual.getExpiresAt().isAfter(ahora)) {
            throw new InvalidRefreshTokenException();
        }
        actual.markUsed(ahora);
        return new Renovacion(actual.getUserId(), crear(actual.getUserId(), actual.getFamilyId()));
    }

    /** Cierra la sesión de ese token. Un token desconocido no es un error: el resultado es el mismo. */
    @Transactional
    public void cerrarSesion(String token) {
        // Con el mismo bloqueo que renovar: si una renovación está en curso, este cierre espera y borra también su token nuevo.
        tokens.findForUpdate(RandomKeys.hash(token)).ifPresent(t -> tokens.deleteByFamilyId(t.getFamilyId()));
    }

    // Cada noche, borra los tokens vencidos.
    @Scheduled(cron = "0 0 4 * * *")
    @Transactional
    public void borrarVencidos() {
        tokens.deleteExpired(Instant.now());
    }

    private String crear(long userId, UUID familia) {
        var token = RandomKeys.generate();
        var vence = Instant.now().plus(jwt.refreshTtl());
        tokens.save(new RefreshToken(userId, RandomKeys.hash(token), familia, vence));
        return token;
    }

    public record Renovacion(long userId, String token) {
    }
}
