package cl.baldovinos.flotas.telemetry;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Duration;
import java.time.Instant;

/** Lo que envía el GPS. recordedAt es opcional: si falta, se usa la hora del servidor. */
public record TelemetryRequest(
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
        @NotNull @PositiveOrZero Double speedKmh,
        @NotNull @DecimalMin("0") @DecimalMax(value = "360", inclusive = false) Double heading,
        Instant recordedAt) {

    @AssertTrue(message = "debe ser un número finito entre 0 y 400 km/h")
    public boolean isSpeedKmhRazonable() {
        return speedKmh == null || (Double.isFinite(speedKmh) && speedKmh <= 400);
    }

    @AssertTrue(message = "no puede ser anterior al año 2000")
    public boolean isRecordedAtRazonable() {
        return recordedAt == null || recordedAt.isAfter(Instant.parse("2000-01-01T00:00:00Z"));
    }

    // Un GPS con el reloj adelantado no debe poder bloquear la última posición durante horas.
    @AssertTrue(message = "no puede estar más de 5 minutos en el futuro")
    public boolean isRecordedAtNotInFuture() {
        return recordedAt == null || recordedAt.isBefore(Instant.now().plus(Duration.ofMinutes(5)));
    }
}
