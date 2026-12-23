package cl.baldovinos.flotas.vehicles;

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
@RestController
@RequestMapping("/api/vehicles")
class VehicleController {

    private final VehicleService service;

    VehicleController(VehicleService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<VehicleResponse.Created> create(@Valid @RequestBody VehicleRequests.Create request) {
        var created = service.create(request);
        return ResponseEntity.created(URI.create("/api/vehicles/" + created.vehicle().id())).body(created);
    }

    @GetMapping
    List<VehicleResponse> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    VehicleResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    VehicleResponse update(@PathVariable long id, @Valid @RequestBody VehicleRequests.Update request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable long id) {
        service.deactivate(id);
    }
}
