package cl.baldovinos.flotas.common;

/** El polígono de una geocerca no se puede usar: la API responde 400. */
public class InvalidAreaException extends RuntimeException {

    public InvalidAreaException(String message) {
        super(message);
    }
}
