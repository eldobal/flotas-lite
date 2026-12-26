package cl.baldovinos.flotas;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.auth.Role;
import cl.baldovinos.flotas.auth.User;
import cl.baldovinos.flotas.auth.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Base común: todos los tests comparten una aplicación y un PostGIS. Arranca en un puerto real para el WebSocket. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.jwt.secret=secreto-de-pruebas-de-al-menos-32-caracteres")
@AutoConfigureMockMvc
@Transactional // deshace los datos de cada test al terminar
public abstract class IntegrationTest {

    protected static final String EMAIL = "tester@flotas.dev";
    protected static final String PASSWORD = "clave-de-prueba";

    @ServiceConnection
    static final PostgreSQLContainer db = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.7").asCompatibleSubstituteFor("postgres"));

    static {
        db.start(); // Testcontainers lo elimina al terminar la JVM.
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected UserRepository users;

    @Autowired
    protected PasswordEncoder encoder;

    @Autowired
    protected JwtEncoder jwtEncoder;

    protected void crearUsuario() {
        if (users.findByEmailIgnoreCase(EMAIL).isEmpty()) {
            users.save(new User(EMAIL, encoder.encode(PASSWORD), "Tester", Role.ADMIN));
        }
    }

    /** Inicia sesión por la API real y devuelve el token. */
    protected String loginToken() throws Exception {
        crearUsuario();
        var body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credenciales(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    /** Los datos de un token válido del usuario de prueba, que ya debe existir. */
    protected JwtClaimsSet.Builder claims(Instant emitido, Instant expira) {
        return claims(EMAIL, emitido, expira);
    }

    protected JwtClaimsSet.Builder claims(String correo, Instant emitido, Instant expira) {
        var usuario = users.findByEmailIgnoreCase(correo).orElseThrow();
        return JwtClaimsSet.builder().subject(correo).claim("uid", usuario.getId())
                .claim("ver", usuario.getTokenVersion()).issuedAt(emitido).expiresAt(expira);
    }

    protected String firmar(JwtClaimsSet claims) {
        return firmar(jwtEncoder, claims);
    }

    protected static String firmar(JwtEncoder encoder, JwtClaimsSet claims) {
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    protected static String credenciales(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
    }
}
