package cl.baldovinos.flotas.auth;

/** Cambió la clave, el rol, el vehículo o el estado de un usuario: sus conexiones abiertas ya no valen. */
public record AccessChangedEvent(long userId) {
}
