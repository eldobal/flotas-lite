package cl.baldovinos.flotas.auth;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Lo que el cliente puede enviar sobre un usuario. */
public final class UserRequests {

    public record Create(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 100) String name,
            @NewPassword String password,
            @NotNull Role role,
            Long vehicleId) {

        @AssertTrue(message = "solo un conductor puede tener un vehículo asignado")
        public boolean isVehiculoSoloDeConductor() {
            return vehicleId == null || role != Role.ADMIN;
        }
    }

    public record Update(
            @NotBlank @Size(max = 100) String name,
            @NotNull Role role,
            Long vehicleId,
            @NotNull Boolean active) {

        @AssertTrue(message = "solo un conductor puede tener un vehículo asignado")
        public boolean isVehiculoSoloDeConductor() {
            return vehicleId == null || role != Role.ADMIN;
        }
    }

    public record ResetPassword(@NewPassword String password) {
    }

    // La actual no sigue la regla nueva: una cuenta antigua puede tener una clave más corta.
    public record ChangePassword(@NotBlank @Size(max = 200) String currentPassword, @NewPassword String newPassword) {
    }

    private UserRequests() {
    }
}
