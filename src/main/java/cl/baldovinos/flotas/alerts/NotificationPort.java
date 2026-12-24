package cl.baldovinos.flotas.alerts;

/** Qué se notifica. Cómo se envía lo decide quien implemente esta interfaz. */
public interface NotificationPort {

    void send(AlertResponse alert);

    /** Si pasa por el freno de avisos repetidos. */
    default boolean limitado() {
        return true;
    }
}
