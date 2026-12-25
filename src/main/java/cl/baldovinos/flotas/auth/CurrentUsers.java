package cl.baldovinos.flotas.auth;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Service;

/**
 * Pasa de un JWT con firma válida al usuario actual. Consulta la base en cada petición: así un cambio de clave,
 * de rol o de estado se aplica al instante, sin esperar a que venza el token.
 */
@Service
public class CurrentUsers {

    private final UserRepository users;

    CurrentUsers(UserRepository users) {
        this.users = users;
    }

    public CurrentUser from(Jwt jwt) {
        // Un token emitido antes de la etapa 15 no trae estos datos: la app renueva y recibe uno nuevo.
        if (!(jwt.getClaim("uid") instanceof Long id) || !(jwt.getClaim("ver") instanceof Long version)) {
            throw new InvalidBearerTokenException("Token sin usuario o versión");
        }
        return users.findById(id)
                .filter(u -> u.aceptaVersion(version))
                .map(u -> new CurrentUser(u.getId(), u.getRole(), u.getVehicleId()))
                .orElseThrow(() -> new InvalidBearerTokenException("Token anulado"));
    }
}
