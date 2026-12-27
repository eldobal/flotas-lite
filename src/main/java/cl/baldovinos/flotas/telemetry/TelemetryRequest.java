package cl.baldovinos.flotas.telemetry;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Instant;

/** Lo que envía el GPS. recordedAt es opcional: si falta, se usa la hora del servidor. */
public record TelemetryRequest(
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
        @NotNull @PositiveOrZero @DecimalMax(value = "400", message = "debe ser de 400 km/h como máximo") Double speedKmh,
        @NotNull @DecimalMin("0") @DecimalMax(value = "360", inclusive = false) Double heading,
        @HoraDeGps Instant recordedAt) {
}
