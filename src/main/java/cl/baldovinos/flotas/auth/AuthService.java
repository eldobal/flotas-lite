package cl.baldovinos.flotas.auth;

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
    // Hash de una clave que nadie usa: permite gastar el mismo tiempo cuando el correo no existe.
    private final String hashFalso;

    AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder jwtEncoder, JwtProperties jwt,
            RefreshTokenService sesiones) {
        this.users = users;
        this.passwords = passwords;
        this.jwtEncoder = jwtEncoder;
        this.jwt = jwt;
        this.sesiones = sesiones;
        this.hashFalso = passwords.encode("clave-que-nadie-usa");
    }

    public LoginResponse login(String email, String password) {
        var user = users.findByEmailIgnoreCase(email.strip());
        boolean valida;
        if (user.isPresent()) {
            valida = passwords.matches(password, user.get().getPasswordHash());
        } else {
            passwords.matches(password, hashFalso);
            valida = false;
        }
        if (!valida) {
            throw new InvalidCredentialsException();
        }
        var usuario = user.get();
        return respuesta(usuario, sesiones.crearSesion(usuario.getId()));
    }

    public LoginResponse refresh(String refreshToken) {
        var renovacion = sesiones.renovar(refreshToken);
        var usuario = users.findById(renovacion.userId()).orElseThrow(InvalidRefreshTokenException::new);
        return respuesta(usuario, renovacion.token());
    }

    public void logout(String refreshToken) {
        sesiones.cerrarSesion(refreshToken);
    }

    private LoginResponse respuesta(User usuario, String refreshToken) {
        return new LoginResponse(emitir(usuario.getEmail()), "Bearer", jwt.ttl().toSeconds(), refreshToken);
    }

    private String emitir(String subject) {
        var ahora = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(subject)
                .issuedAt(ahora)
                .expiresAt(ahora.plus(jwt.ttl()))
                .build();
        var cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
    }
}
