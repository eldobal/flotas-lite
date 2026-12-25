package cl.baldovinos.flotas.auth;

import cl.baldovinos.flotas.common.RandomKeys;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Las sesiones: cada login abre una, cada renovación cambia su token y el logout la cierra. */
@Service
public class RefreshTokenService {

    /** Si se pierde la respuesta de una renovación, la app reintenta con el mismo token: no es un robo. */
    private static final Duration REINTENTO = Duration.ofSeconds(30);

    private final RefreshTokenRepository tokens;
    private final UserRepository users;
    private final JwtProperties jwt;

    RefreshTokenService(RefreshTokenRepository tokens, UserRepository users, JwtProperties jwt) {
        this.tokens = tokens;
        this.users = users;
        this.jwt = jwt;
    }

    /** Abre una sesión nueva y devuelve su token. */
    @Transactional
    public String crearSesion(User usuario) {
        return crear(usuario, UUID.randomUUID());
    }

    /**
     * Cambia el token usado por uno nuevo de la misma sesión. Si llega un token usado hace más de 30 segundos,
     * alguien lo copió: se cierra toda la sesión. El noRollbackFor hace que ese cierre se guarde aunque la respuesta sea un 401.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public Renovacion renovar(String token) {
        var actual = tokens.findForUpdate(RandomKeys.hash(token)).orElseThrow(InvalidRefreshTokenException::new);
        var ahora = Instant.now();
        if (actual.getUsedAt() != null && actual.getUsedAt().plus(REINTENTO).isBefore(ahora)) {
            tokens.deleteByFamilyId(actual.getFamilyId());
            throw new InvalidRefreshTokenException();
        }
        if (!actual.getExpiresAt().isAfter(ahora)) {
            throw new InvalidRefreshTokenException();
        }
        // Tras un cambio de clave, el token lleva una versión anterior a la del usuario.
        var usuario = users.findById(actual.getUserId())
                .filter(u -> u.aceptaVersion(actual.getTokenVersion()))
                .orElseThrow(InvalidRefreshTokenException::new);
        // El plazo cuenta desde el primer uso: reintentar no lo alarga.
        if (actual.getUsedAt() == null) {
            actual.markUsed(ahora);
        }
        return new Renovacion(usuario, crear(usuario, actual.getFamilyId()));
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

    // Guarda la versión que se leyó al validar: si la clave cambia a la vez, este token ya nace anulado.
    private String crear(User usuario, UUID familia) {
        var token = RandomKeys.generate();
        var vence = Instant.now().plus(jwt.refreshTtl());
        tokens.save(new RefreshToken(usuario.getId(), RandomKeys.hash(token), familia, usuario.getTokenVersion(),
                vence));
        return token;
    }

    public record Renovacion(User usuario, String token) {
    }
}
