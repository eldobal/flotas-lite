package cl.baldovinos.flotas.auth;

import cl.baldovinos.flotas.common.ConflictException;
import cl.baldovinos.flotas.common.InvalidFieldException;
import cl.baldovinos.flotas.common.NotFoundException;
import java.util.List;
import java.util.Objects;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Alta y edición de usuarios, y cambios de clave. Cada cambio de acceso cierra las conexiones de ese usuario. */
@Service
@Transactional
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final LoginLimiter limiter;
    private final ApplicationEventPublisher events;

    UserService(UserRepository users, PasswordEncoder passwords, LoginLimiter limiter,
            ApplicationEventPublisher events) {
        this.users = users;
        this.passwords = passwords;
        this.limiter = limiter;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return users.findAllByOrderByNameAscIdAsc().stream().map(UserResponse::from).toList();
    }

    public UserResponse create(UserRequests.Create request) {
        exigirVehiculoSoloDeConductor(request.role(), request.vehicleId());
        var nombre = request.name().strip();
        var usuario = new User(request.email(), passwords.encode(request.password()), nombre, request.role());
        usuario.update(nombre, request.role(), request.vehicleId(), true);
        return UserResponse.from(save(usuario));
    }

    public UserResponse update(CurrentUser actor, long id, UserRequests.Update request) {
        exigirVehiculoSoloDeConductor(request.role(), request.vehicleId());
        // Las ediciones van de a una: si dos administradores se quitan el rol a la vez, el segundo ya no lo tiene aquí.
        if (users.lockActiveAdmins().stream().noneMatch(a -> a.getId() == actor.id())) {
            throw new AccessDeniedException("Ya no es administrador");
        }
        if (id == actor.id() && (request.role() != Role.ADMIN || !request.active())) {
            throw new ConflictException("No puedes quitarte el rol de administrador ni desactivar tu propia cuenta");
        }
        var usuario = find(id);
        boolean cambiaAcceso = usuario.getRole() != request.role() || usuario.isActive() != request.active()
                || !Objects.equals(usuario.getVehicleId(), request.vehicleId());
        usuario.update(request.name().strip(), request.role(), request.vehicleId(), request.active());
        save(usuario);
        if (cambiaAcceso) {
            events.publishEvent(new AccessChangedEvent(id));
        }
        return UserResponse.from(usuario);
    }

    /** Para quien olvidó su clave. La propia se cambia con changeOwnPassword, que exige la actual. */
    public void resetPassword(CurrentUser actor, long id, String nueva) {
        if (id == actor.id()) {
            throw new ConflictException("Cambia tu propia clave en PUT /api/auth/password");
        }
        cambiarClave(find(id), nueva);
    }

    public void changeOwnPassword(CurrentUser actor, UserRequests.ChangePassword request, String ip) {
        var usuario = find(actor.id());
        // El mismo contador del login: un token robado no sirve para adivinar la clave.
        limiter.verificar(usuario.getEmail(), ip);
        if (!passwords.matches(request.currentPassword(), usuario.getPasswordHash())) {
            limiter.fallo(usuario.getEmail(), ip);
            // 400 y no 401: con un 401 la app renueva el token y reintenta, y gastaría dos intentos.
            throw new InvalidFieldException("currentPassword", "no es tu clave actual");
        }
        cambiarClave(usuario, request.newPassword());
    }

    private static void exigirVehiculoSoloDeConductor(Role role, Long vehicleId) {
        if (role == Role.ADMIN && vehicleId != null) {
            throw new InvalidFieldException("vehicleId", "solo un conductor puede tener un vehículo asignado");
        }
    }

    private void cambiarClave(User usuario, String nueva) {
        usuario.changePassword(passwords.encode(nueva));
        limiter.olvidar(usuario.getEmail()); // si estaba bloqueado por intentos fallidos, entra ya con la nueva
        events.publishEvent(new AccessChangedEvent(usuario.getId()));
    }

    // Con bloqueo: dos cambios de clave a la vez dejarían la misma versión y un token viejo seguiría sirviendo.
    private User find(long id) {
        return users.findForUpdate(id).orElseThrow(() -> new NotFoundException("No existe el usuario " + id));
    }

    private User save(User usuario) {
        try {
            // flush: envía el SQL ahora, para que el error de la base ocurra dentro de este try.
            return users.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException cause) {
                if ("ux_users_email".equals(cause.getConstraintName())) {
                    throw new ConflictException("Ya existe un usuario con el correo " + usuario.getEmail());
                }
                if ("users_vehicle_id_fkey".equals(cause.getConstraintName())) {
                    throw new InvalidFieldException("vehicleId", "no existe ese vehículo");
                }
            }
            throw e;
        }
    }
}
