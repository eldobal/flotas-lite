package cl.baldovinos.flotas.auth;

/** accessToken va en Authorization: Bearer. refreshToken sirve solo para pedir otro par en /api/auth/refresh. */
public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds, String refreshToken) {
}
