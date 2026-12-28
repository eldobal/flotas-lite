package cl.baldovinos.flotas.auth;

import cl.baldovinos.flotas.common.RandomKeys;
import java.time.Instant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Verifica credenciales, emite el JWT y mantiene las sesiones. */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwt;
    private final RefreshTokenService sesiones;
    private final LoginLimiter limiter;
    // Hash de una clave que nadie usa: permite gastar el mismo tiempo cuando el correo no existe.
    private final String hashFalso;

    AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder jwtEncoder, JwtProperties jwt,
            RefreshTokenService sesiones, LoginLimiter limiter) {
        this.users = users;
        this.passwords = passwords;
        this.jwtEncoder = jwtEncoder;
        this.jwt = jwt;
        this.sesiones = sesiones;
        this.limiter = limiter;
        this.hashFalso = passwords.encode(RandomKeys.generate());
    }

    public LoginResponse login(String email, String password, String ip) {
        limiter.verificar(email, ip);
        var user = users.findByEmailIgnoreCase(email.strip());
        boolean valida;
        if (user.isPresent()) {
            valida = passwords.matches(password, user.get().getPasswordHash()) && user.get().isActive();
        } else {
            passwords.matches(password, hashFalso);
            valida = false;
        }
        if (!valida) {
            limiter.fallo(email, ip);
            throw new InvalidCredentialsException();
        }
        limiter.exito(email, ip);
        var usuario = user.get();
        return respuesta(usuario, sesiones.crearSesion(usuario));
    }

    public LoginResponse refresh(String refreshToken) {
        var renovacion = sesiones.renovar(refreshToken);
        return respuesta(renovacion.usuario(), renovacion.token());
    }

    public void logout(String refreshToken) {
        sesiones.cerrarSesion(refreshToken);
    }

    private LoginResponse respuesta(User usuario, String refreshToken) {
        return new LoginResponse(emitir(usuario), "Bearer", jwt.ttl().toSeconds(), refreshToken,
                usuario.getRole(), usuario.getVehicleId());
    }

    private String emitir(User usuario) {
        var ahora = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(usuario.getEmail())
                .claim("uid", usuario.getId())
                .claim("ver", usuario.getTokenVersion())
                .issuedAt(ahora)
                .expiresAt(ahora.plus(jwt.ttl()))
                .build();
        var cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
    }
}
