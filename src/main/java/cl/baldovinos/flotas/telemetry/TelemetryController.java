package cl.baldovinos.flotas.telemetry;

import cl.baldovinos.flotas.telemetry.TelemetryResponses.PositionView;
import cl.baldovinos.flotas.telemetry.TelemetryResponses.Saved;
import cl.baldovinos.flotas.telemetry.TelemetryResponses.SavedBatch;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Telemetría", description = "Lecturas del GPS, historial y viajes")
@RestController
class TelemetryController {

    private final TelemetryService service;

    TelemetryController(TelemetryService service) {
        this.service = service;
    }

    /** Lo llama el GPS con su clave en la cabecera X-Device-Key. No usa JWT. */
    @Operation(summary = "Envía una lectura del GPS",
            description = "Lo llama el GPS con su clave en X-Device-Key; no usa JWT. Responde el id de la lectura guardada. "
                    + "Reenviar una lectura con el mismo recordedAt no la duplica: responde el id de la original.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Lectura guardada"),
            @ApiResponse(responseCode = "401", description = "Falta la clave o no corresponde a ningún vehículo")
    })
    @PostMapping("/api/telemetry")
    ResponseEntity<Saved> ingest(@RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @Valid @RequestBody TelemetryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new Saved(service.ingest(deviceKey, request).id()));
    }

    /** Varias lecturas de una vez, con la misma clave. */
    @Operation(summary = "Envía un lote de lecturas acumuladas",
            description = "De 1 a 200 lecturas, cada una con recordedAt (hora del GPS). Todo o nada: si una no es válida, "
                    + "no se guarda ninguna. Reenviar el mismo lote no duplica: las lecturas con un recordedAt ya guardado se ignoran. "
                    + "Responde cuántas eran nuevas ('saved'), que puede ser 0.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Lote guardado"),
            @ApiResponse(responseCode = "400", description = "Lote vacío, con más de 200 lecturas, o alguna lectura sin recordedAt"),
            @ApiResponse(responseCode = "401", description = "Falta la clave o no corresponde a ningún vehículo")
    })
    @PostMapping("/api/telemetry/batch")
    ResponseEntity<SavedBatch> ingestBatch(@RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @Valid @RequestBody TelemetryBatchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new SavedBatch(service.ingestBatch(deviceKey, request.readings())));
    }

    @Operation(summary = "Viajes, paradas y distancia de un vehículo",
            description = "Por defecto, las últimas 24 horas; el rango máximo es de 7 días. Detenido: menos de 3 km/h. "
                    + "Parada: detenido 5 minutos o más en el mismo lugar (100 metros), aunque el GPS se apague. "
                    + "Un silencio de más de 10 minutos con cambio de lugar corta el viaje. Un viaje de menos de 100 metros se omite. "
                    + "Se calcula al pedirlo; la retención de posiciones es de 30 días.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "'from' posterior a 'to', o rango mayor a 7 días"),
            @ApiResponse(responseCode = "404", description = "No existe el vehículo")
    })
    @GetMapping("/api/vehicles/{id}/trips")
    Trips.Summary trips(@PathVariable long id,
            @Parameter(description = "Inicio del rango (ISO-8601). Por defecto, 24 horas antes de 'to'.")
            @RequestParam(required = false) Instant from,
            @Parameter(description = "Fin del rango (ISO-8601). Por defecto, ahora.")
            @RequestParam(required = false) Instant to) {
        return service.trips(id, from, to);
    }

    @Operation(summary = "Historial de posiciones, paginado",
            description = "Las más recientes primero. Sin 'before' trae la primera página. Para la siguiente, envía "
                    + "'before' y 'beforeId' con la hora e id del último elemento recibido. Ambos van juntos: si envías "
                    + "solo uno, responde 400.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "'from' posterior a 'to', cursor incompleto, o 'limit' fuera de 1-500"),
            @ApiResponse(responseCode = "404", description = "No existe el vehículo")
    })
    @GetMapping("/api/vehicles/{id}/positions")
    List<PositionView> history(@PathVariable long id,
            @Parameter(description = "Desde esta hora (ISO-8601). Opcional.")
            @RequestParam(required = false) Instant from,
            @Parameter(description = "Hasta esta hora (ISO-8601). Opcional.")
            @RequestParam(required = false) Instant to,
            @Parameter(description = "Cursor: hora del último elemento de la página anterior. Va con beforeId.")
            @RequestParam(required = false) Instant before,
            @Parameter(description = "Cursor: id del último elemento de la página anterior. Va con before.")
            @RequestParam(required = false) Long beforeId,
            @Parameter(description = "Cantidad por página, de 1 a 500.")
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return service.history(id, from, to, before, beforeId, limit);
    }
}
