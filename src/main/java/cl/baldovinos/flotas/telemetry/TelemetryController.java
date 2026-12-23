package cl.baldovinos.flotas.telemetry;

import cl.baldovinos.flotas.telemetry.TelemetryResponses.PositionView;
import cl.baldovinos.flotas.telemetry.TelemetryResponses.Saved;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TelemetryController {

    private final TelemetryService service;

    TelemetryController(TelemetryService service) {
        this.service = service;
    }

    /** Lo llama el GPS con su clave en la cabecera X-Device-Key. No usa JWT. */
    @PostMapping("/api/telemetry")
    ResponseEntity<Saved> ingest(@RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @Valid @RequestBody TelemetryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new Saved(service.ingest(deviceKey, request)));
    }

    @GetMapping("/api/vehicles/{id}/positions")
    List<PositionView> history(@PathVariable long id,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return service.history(id, limit);
    }
}
