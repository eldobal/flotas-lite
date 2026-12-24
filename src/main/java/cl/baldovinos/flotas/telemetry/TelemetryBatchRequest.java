package cl.baldovinos.flotas.telemetry;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;

/** Lecturas que un GPS acumuló sin conexión. Todas traen su hora. */
public record TelemetryBatchRequest(
        @NotEmpty @Size(max = 200) List<@NotNull @Valid TelemetryRequest> readings) {

    @AssertTrue(message = "cada lectura debe traer recordedAt")
    public boolean isRecordedAtEnTodas() {
        return readings == null || readings.stream().filter(Objects::nonNull).allMatch(r -> r.recordedAt() != null);
    }
}
