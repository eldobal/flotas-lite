package cl.baldovinos.flotas.alerts;

/** Se guardó una alerta. Escúchalo después del commit para avisar hacia fuera. */
public record AlertCreatedEvent(AlertResponse alert) {
}
