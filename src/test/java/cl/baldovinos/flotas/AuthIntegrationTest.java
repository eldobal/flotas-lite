package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.auth.Role;
import cl.baldovinos.flotas.auth.User;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.ResultActions;

class AuthIntegrationTest extends IntegrationTest {

    @LocalServerPort
    int port;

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
        crearUsuario();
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
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas['cl.baldovinos.flotas.auth.UserRequests.Create'].properties.email").exists())
                .andExpect(jsonPath("$.components.schemas['cl.baldovinos.flotas.geofences.GeofenceRequests.Create'].properties.area").exists());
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

    @Test
    void sinDeclararElTamanoTambienSeLimitaElCuerpo() throws Exception {
        // Por el puerto real: solo un cliente de verdad envía un cuerpo sin Content-Length.
        assertThat(enviarSinTamano("{\"readings\":[" + "{},".repeat(30_000) + "{}]}")).isEqualTo(413);
        assertThat(enviarSinTamano("{\"lat\":-33.4,\"lng\":-70.6,\"speedKmh\":1,\"heading\":0}")).isEqualTo(401);
    }

    private int enviarSinTamano(String json) throws Exception {
        try (var cliente = HttpClient.newHttpClient()) {
            var ruta = json.contains("readings") ? "/api/telemetry/batch" : "/api/telemetry";
            return cliente.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + ruta))
                    .header("Content-Type", "application/json")
                    .POST(BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))))
                    .build(), BodyHandlers.discarding()).statusCode();
        }
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(email, password)));
    }

    private String tokenVencido() {
        var hace2Horas = Instant.now().minus(Duration.ofHours(2));
        return firmar(claims(hace2Horas, hace2Horas.plus(Duration.ofHours(1))).build());
    }

    private String tokenFirmadoConOtraClave() {
        var clave = new SecretKeySpec("otra-clave-que-no-es-la-buena-123456".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var otroEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(clave));
        var ahora = Instant.now();
        return firmar(otroEncoder, claims(ahora, ahora.plus(Duration.ofHours(1))).build());
    }
}
