package cl.baldovinos.flotas.auth;

/** Quien hace la petición, con su rol y vehículo de este momento. vehicleId es null si no tiene uno asignado. */
public record CurrentUser(long id, Role role, Long vehicleId) {
}
