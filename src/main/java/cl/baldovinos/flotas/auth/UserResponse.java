package cl.baldovinos.flotas.auth;

/** vehicleId es null en un administrador y en un conductor sin vehículo. */
public record UserResponse(Long id, String email, String name, Role role, Long vehicleId, boolean active) {

    static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getName(), u.getRole(), u.getVehicleId(), u.isActive());
    }
}
