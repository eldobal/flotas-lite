package cl.baldovinos.flotas.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Autenticación", description = "Inicio de sesión y renovación de tokens")
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthService auth;
    private final UserService users;

    AuthController(AuthService auth, UserService users) {
        this.auth = auth;
        this.users = users;
    }

    @Operation(summary = "Inicia sesión", description = "Devuelve un access token (JWT), un refresh token, el rol y el vehículo asignado.")
    @ApiResponse(responseCode = "429", description = "Demasiados intentos fallidos; espera antes de reintentar")
    @PostMapping("/login")
    LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return auth.login(request.email(), request.password(), http.getRemoteAddr());
    }

    @Operation(summary = "Renueva la sesión", description = "Entrega un par nuevo de tokens. El refresh token usado deja de servir a los 30 segundos, por si la respuesta se pierde y hay que reintentar. Trae el rol y el vehículo actuales.")
    @PostMapping("/refresh")
    LoginResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return auth.refresh(request.refreshToken());
    }

    @Operation(summary = "Cierra la sesión", description = "Revoca el refresh token recibido.")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshRequest request) {
        auth.logout(request.refreshToken());
    }

    @Operation(summary = "Tu acceso actual", description = "Devuelve tu rol y tu vehículo de este momento. Consúltalo cada vez que conectes el WebSocket, antes de suscribirte.")
    @GetMapping("/me")
    AccessResponse me(@AuthenticationPrincipal CurrentUser usuario) {
        return new AccessResponse(usuario.role(), usuario.vehicleId());
    }

    @Operation(summary = "Cambia tu clave", description = "Exige la clave actual. Cierra todas tus sesiones, también esta: hay que volver a iniciar sesión.")
    @ApiResponse(responseCode = "429", description = "Demasiados intentos fallidos; espera antes de reintentar")
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@AuthenticationPrincipal CurrentUser usuario,
            @Valid @RequestBody UserRequests.ChangePassword request, HttpServletRequest http) {
        users.changeOwnPassword(usuario, request, http.getRemoteAddr());
    }
}
