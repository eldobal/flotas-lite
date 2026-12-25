package cl.baldovinos.flotas.alerts;

import cl.baldovinos.flotas.auth.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Alertas", description = "Avisos de geocercas, exceso de velocidad y vehículo sin señal")
@RestController
@RequestMapping("/api/alerts")
class AlertController {

    private final AlertService service;

    AlertController(AlertService service) {
        this.service = service;
    }

    /** Con open=true, solo las que nadie ha reconocido. */
    @Operation(summary = "Lista las alertas, más recientes primero",
            description = "Tipos: GEOFENCE_ENTER, GEOFENCE_EXIT, OVERSPEED y NO_SIGNAL (vehículo sin lecturas por más de 5 minutos). Con open=true, solo las no reconocidas. Un conductor recibe solo las de su vehículo.")
    @GetMapping
    List<AlertResponse> list(@AuthenticationPrincipal CurrentUser usuario,
            @RequestParam(defaultValue = "false") boolean open,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return service.list(usuario, open, limit);
    }

    @Operation(summary = "Marca una alerta como reconocida")
    @PostMapping("/{id}/acknowledge")
    AlertResponse acknowledge(@PathVariable long id) {
        return service.acknowledge(id);
    }

    @Operation(summary = "Marca varias alertas como reconocidas",
            description = "Hasta 500 ids en una sola petición. Los ids que no existen se ignoran.")
    @PostMapping("/acknowledge")
    List<AlertResponse> acknowledgeAll(@Valid @RequestBody Reconocer request) {
        return service.acknowledgeAll(request.ids());
    }

    record Reconocer(@NotEmpty @Size(max = 500) List<@NotNull Long> ids) {
    }
}
