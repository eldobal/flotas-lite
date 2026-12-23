package cl.baldovinos.flotas.alerts;

/** Qué se notifica. Cómo se envía lo decide quien implemente esta interfaz. */
public interface NotificationPort {

    void send(AlertResponse alert);
}
