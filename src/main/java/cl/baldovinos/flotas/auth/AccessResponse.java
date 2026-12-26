package cl.baldovinos.flotas.auth;

/** Lo que la app necesita para elegir pantallas y temas. vehicleId es null si no tiene un vehículo asignado. */
public record AccessResponse(Role role, Long vehicleId) {
}
