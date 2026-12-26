package cl.baldovinos.flotas.common;

/** Un campo con buen formato que no se puede aceptar: la API responde 400 y dice cuál. */
public class InvalidFieldException extends RuntimeException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() { return field; }
}
