package cl.baldovinos.flotas.vehicles;

import cl.baldovinos.flotas.auth.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Traduce HTTP a llamadas del servicio. Sin reglas de negocio. */
@Tag(name = "Vehículos", description = "Alta, consulta, edición y baja de vehículos")
@RestController
@RequestMapping("/api/vehicles")
class VehicleController {

    private final VehicleService service;

    VehicleController(VehicleService service) {
        this.service = service;
    }

    @Operation(summary = "Crea un vehículo", description = "Responde la clave del dispositivo (deviceKey) solo en esta respuesta; el GPS la envía en X-Device-Key. Luego solo se guarda su hash.")
    @PostMapping
    ResponseEntity<VehicleResponse.Created> create(@Valid @RequestBody VehicleRequests.Create request) {
        var created = service.create(request);
        return ResponseEntity.created(URI.create("/api/vehicles/" + created.vehicle().id())).body(created);
    }

    @Operation(summary = "Lista los vehículos", description = "Incluye la última posición conocida de cada uno. Un conductor recibe solo el suyo.")
    @GetMapping
    List<VehicleResponse> list(@AuthenticationPrincipal CurrentUser usuario) {
        return service.list(usuario);
    }

    @Operation(summary = "Obtiene un vehículo")
    @GetMapping("/{id}")
    VehicleResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @Operation(summary = "Edita un vehículo")
    @PutMapping("/{id}")
    VehicleResponse update(@PathVariable long id, @Valid @RequestBody VehicleRequests.Update request) {
        return service.update(id, request);
    }

    @Operation(summary = "Genera una clave GPS nueva", description = "La clave anterior deja de funcionar al instante. La nueva se responde solo en esta respuesta.")
    @PostMapping("/{id}/device-key")
    VehicleResponse.Created regenerateKey(@PathVariable long id) {
        return service.regenerateKey(id);
    }

    @Operation(summary = "Desactiva un vehículo", description = "No borra el registro: deja de aceptar lecturas.")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable long id) {
        service.deactivate(id);
    }
}
