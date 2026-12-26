package cl.baldovinos.flotas.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Usuarios", description = "Administradores y conductores. Solo para administradores.")
@RestController
@RequestMapping("/api/users")
class UserController {

    private final UserService service;

    UserController(UserService service) {
        this.service = service;
    }

    @Operation(summary = "Lista los usuarios", description = "Incluye los desactivados.")
    @GetMapping
    List<UserResponse> list() {
        return service.list();
    }

    @Operation(summary = "Crea un usuario", description = "role es ADMIN o DRIVER. vehicleId es opcional y solo vale para un conductor.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    UserResponse create(@Valid @RequestBody UserRequests.Create request) {
        return service.create(request);
    }

    @Operation(summary = "Edita un usuario", description = "Reemplaza todos los campos: sin vehicleId, el conductor queda sin vehículo. Con active en false no puede entrar y pierde sus sesiones. El correo no se cambia.")
    @PutMapping("/{id}")
    UserResponse update(@AuthenticationPrincipal CurrentUser actor, @PathVariable long id,
            @Valid @RequestBody UserRequests.Update request) {
        return service.update(actor, id, request);
    }

    @Operation(summary = "Restablece la clave de otro usuario", description = "Cierra todas sus sesiones. La propia se cambia en PUT /api/auth/password.")
    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@AuthenticationPrincipal CurrentUser actor, @PathVariable long id,
            @Valid @RequestBody UserRequests.ResetPassword request) {
        service.resetPassword(actor, id, request.password());
    }
}
