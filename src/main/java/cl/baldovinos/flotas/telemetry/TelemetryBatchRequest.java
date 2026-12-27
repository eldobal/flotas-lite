package cl.baldovinos.flotas.telemetry;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Lecturas que un GPS acumuló sin conexión. Todas traen su hora: lo comprueba TelemetryService. */
public record TelemetryBatchRequest(
        @NotEmpty @Size(max = 200) List<@NotNull @Valid TelemetryRequest> readings) {
}
