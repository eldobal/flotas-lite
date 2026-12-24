package cl.baldovinos.flotas.geofences;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@Tag(name = "Geocercas", description = "Zonas que disparan alertas de entrada y salida")
@RestController
@RequestMapping("/api/geofences")
class GeofenceController {

    private final GeofenceService service;

    GeofenceController(GeofenceService service) {
        this.service = service;
    }

    @Operation(summary = "Crea una geocerca")
    @PostMapping
    ResponseEntity<Geofence> create(@Valid @RequestBody GeofenceRequests.Create request) {
        var created = service.create(request);
        return ResponseEntity.created(URI.create("/api/geofences/" + created.id())).body(created);
    }

    @Operation(summary = "Lista las geocercas")
    @GetMapping
    List<Geofence> list() {
        return service.list();
    }

    @Operation(summary = "Obtiene una geocerca")
    @GetMapping("/{id}")
    Geofence get(@PathVariable long id) {
        return service.get(id);
    }

    @Operation(summary = "Edita una geocerca")
    @PutMapping("/{id}")
    Geofence update(@PathVariable long id, @Valid @RequestBody GeofenceRequests.Update request) {
        return service.update(id, request);
    }

    @Operation(summary = "Desactiva una geocerca", description = "No borra el registro.")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable long id) {
        service.deactivate(id);
    }
}
