package cl.baldovinos.flotas.telemetry;

/** El GPS envió una lectura válida. nueva es false si ya estaba guardada. */
public record ReadingReceivedEvent(boolean nueva) {
}
