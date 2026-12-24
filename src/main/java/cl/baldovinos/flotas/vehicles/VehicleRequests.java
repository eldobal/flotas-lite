package cl.baldovinos.flotas.vehicles;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Lo que el cliente puede enviar. Los campos que no estén aquí se ignoran. */
public final class VehicleRequests {

    // Letras, números y guiones; se aceptan espacios alrededor porque luego se recortan.
    private static final String PLATE = "\\s*[A-Za-z0-9-]{4,10}\\s*";
    private static final String PLATE_MESSAGE = "debe tener entre 4 y 10 letras, números o guiones";

    public record Create(
            @NotNull @Pattern(regexp = PLATE, message = PLATE_MESSAGE) String plate,
            @NotBlank @Size(max = 100) String name,
            @NotNull @Positive Double speedLimitKmh) {

        @jakarta.validation.constraints.AssertTrue(message = "debe ser un número finito entre 0 y 400 km/h")
        public boolean isLimiteRazonable() {
            return speedLimitKmh == null || (Double.isFinite(speedLimitKmh) && speedLimitKmh <= 400);
        }
    }

    public record Update(
            @NotNull @Pattern(regexp = PLATE, message = PLATE_MESSAGE) String plate,
            @NotBlank @Size(max = 100) String name,
            @NotNull @Positive Double speedLimitKmh,
            @NotNull Boolean active) {

        @jakarta.validation.constraints.AssertTrue(message = "debe ser un número finito entre 0 y 400 km/h")
        public boolean isLimiteRazonable() {
            return speedLimitKmh == null || (Double.isFinite(speedLimitKmh) && speedLimitKmh <= 400);
        }
    }

    private VehicleRequests() {
    }
}
