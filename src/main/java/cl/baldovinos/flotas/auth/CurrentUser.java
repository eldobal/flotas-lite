package cl.baldovinos.flotas.auth;

/** Quien hace la petición, con su rol y vehículo de este momento. vehicleId es null si no tiene uno asignado. */
public record CurrentUser(long id, Role role, Long vehicleId) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    /** Un administrador ve cualquier vehículo; un conductor, solo el suyo. Sin vehículo asignado, ninguno. */
    public boolean puedeVer(String idDeVehiculo) {
        return isAdmin() || vehicleId != null && vehicleId.toString().equals(idDeVehiculo);
    }
}
