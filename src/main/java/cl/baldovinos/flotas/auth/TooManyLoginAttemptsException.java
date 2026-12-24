package cl.baldovinos.flotas.auth;

/** Demasiados intentos para este correo: la API responde 429. El mensaje no dice si la cuenta existe. */
public class TooManyLoginAttemptsException extends RuntimeException {
    public TooManyLoginAttemptsException() {
        super("Demasiados intentos fallidos: espera 15 minutos");
    }
}
