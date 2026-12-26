package cl.baldovinos.flotas.auth;

/**
 * accessToken va en Authorization: Bearer. refreshToken sirve solo para pedir otro par en /api/auth/refresh.
 * role y vehicleId le dicen a la app qué pantallas mostrar y qué temas escuchar; el permiso lo decide siempre el servidor.
 */
public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds, String refreshToken,
        Role role, Long vehicleId) {
}
