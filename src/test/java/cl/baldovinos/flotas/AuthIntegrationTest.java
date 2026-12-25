package cl.baldovinos.flotas;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.auth.Role;
import cl.baldovinos.flotas.auth.User;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.ResultActions;

class AuthIntegrationTest extends IntegrationTest {

    @Autowired
    JwtEncoder jwtEncoder;

    @Test
    void loginDevuelveUnTokenYAceptaElCorreoEnMayusculas() throws Exception {
        crearUsuario();
        login(EMAIL.toUpperCase(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(3600));
    }

    @Test
    void contrasenaMalaYCorreoInexistenteDevuelvenElMismoError() throws Exception {
        crearUsuario();
        login(EMAIL, "clave-equivocada").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Correo o contraseña incorrectos"));
        login("nadie@flotas.dev", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Correo o contraseña incorrectos"));
    }

    @Test
    void sinTokenOConTokenInvalidoDevuelve401() throws Exception {
        mvc.perform(get("/api/vehicles")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        mvc.perform(get("/api/vehicles").header("Authorization", "Bearer basura"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/vehicles").header("Authorization", "Bearer " + tokenVencido()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/vehicles").header("Authorization", "Bearer " + tokenFirmadoConOtraClave()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void conTokenValidoLaApiResponde() throws Exception {
        mvc.perform(get("/api/vehicles").header("Authorization", "Bearer " + loginToken()))
                .andExpect(status().isOk());
    }

    @Test
    void corsSoloAceptaElOrigenConfigurado() throws Exception {
        mvc.perform(options("/api/vehicles").header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
        mvc.perform(options("/api/vehicles").header("Origin", "https://malo.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void laDocumentacionDeLaApiEsPublica() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void tras5FallosElCorreoSeBloqueaYNiLaClaveCorrectaEntra() throws Exception {
        // Correo propio del test: el contador de intentos vive mientras corre la aplicación de pruebas.
        var correo = "bloqueo-" + java.util.UUID.randomUUID() + "@flotas.dev";
        users.save(new User(correo, encoder.encode(PASSWORD), "Bloqueo", Role.ADMIN));
        for (int i = 0; i < 5; i++) {
            login(correo, "mala").andExpect(status().isUnauthorized());
        }
        login(correo, PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void unCuerpoDemasiadoGrandeDevuelve413() throws Exception {
        var grande = "{\"email\":\"a@flotas.dev\",\"password\":\"" + "a".repeat(70_000) + "\"}";
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(grande))
                .andExpect(status().isPayloadTooLarge());
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(email, password)));
    }

    private String tokenVencido() {
        var hace2Horas = Instant.now().minus(Duration.ofHours(2));
        var claims = JwtClaimsSet.builder().subject(EMAIL)
                .issuedAt(hace2Horas).expiresAt(hace2Horas.plus(Duration.ofHours(1))).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private String tokenFirmadoConOtraClave() {
        var clave = new SecretKeySpec("otra-clave-que-no-es-la-buena-123456".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var otroEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(clave));
        var ahora = Instant.now();
        var claims = JwtClaimsSet.builder().subject(EMAIL)
                .issuedAt(ahora).expiresAt(ahora.plus(Duration.ofHours(1))).build();
        return otroEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
