package cl.baldovinos.flotas.auth;

/** El token no existe, venció o ya se usó. Mismo mensaje en los tres casos. */
public class InvalidRefreshTokenException extends RuntimeException {

    public InvalidRefreshTokenException() {
        super("La sesión no es válida: vuelve a iniciar sesión");
    }
}
