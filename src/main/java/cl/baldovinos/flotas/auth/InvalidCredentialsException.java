package cl.baldovinos.flotas.auth;

/** Mismo mensaje para correo inexistente y contraseña mala: no revela qué cuentas existen. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Correo o contraseña incorrectos");
    }
}
