package cl.baldovinos.flotas.alerts;

/** Alguien reconoció una alerta que estaba pendiente. */
public record AlertAcknowledgedEvent(AlertResponse alert) {
}
