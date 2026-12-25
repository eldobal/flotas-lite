package cl.baldovinos.flotas;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.auth.User;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.test.web.servlet.ResultActions;

/** Un token con firma válida y sin vencer deja de servir si el usuario cambia de clave o se desactiva. */
class TokenRevocationIntegrationTest extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    EntityManager em;

    @Test
    void cambiarLaClaveAnulaLosDosTokens() throws Exception {
        var sesion = login(PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String acceso = JsonPath.read(sesion, "$.accessToken");
        String renovacion = JsonPath.read(sesion, "$.refreshToken");
        pedirVehiculos(acceso).andExpect(status().isOk());

        usuario().changePassword(encoder.encode("otra-clave-de-prueba"));

        pedirVehiculos(acceso).andExpect(status().isUnauthorized());
        renovar(renovacion).andExpect(status().isUnauthorized());
        login(PASSWORD).andExpect(status().isUnauthorized());

        // Entrar con la clave nueva da tokens que sí sirven, también al renovar.
        var nueva = login("otra-clave-de-prueba").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        pedirVehiculos(JsonPath.read(nueva, "$.accessToken")).andExpect(status().isOk());
        var renovada = renovar(JsonPath.read(nueva, "$.refreshToken")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        pedirVehiculos(JsonPath.read(renovada, "$.accessToken")).andExpect(status().isOk());
    }

    @Test
    void unUsuarioDesactivadoNoEntraNiConSusTokensNiConSuClave() throws Exception {
        var sesion = login(PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        em.flush();
        jdbc.sql("UPDATE users SET active = FALSE WHERE email = ?").param(EMAIL).update();
        em.clear();

        pedirVehiculos(JsonPath.read(sesion, "$.accessToken")).andExpect(status().isUnauthorized());
        renovar(JsonPath.read(sesion, "$.refreshToken")).andExpect(status().isUnauthorized());
        login(PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void unTokenSinVersionComoLosAnterioresDa401() throws Exception {
        crearUsuario();
        var ahora = Instant.now();
        var antiguo = JwtClaimsSet.builder().subject(EMAIL).issuedAt(ahora).expiresAt(ahora.plusSeconds(600)).build();

        pedirVehiculos(firmar(antiguo)).andExpect(status().isUnauthorized());
        pedirVehiculos(firmar(claims(ahora, ahora.plusSeconds(600)).build())).andExpect(status().isOk());
    }

    private User usuario() {
        return users.findByEmailIgnoreCase(EMAIL).orElseThrow();
    }

    private ResultActions login(String clave) throws Exception {
        crearUsuario();
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(EMAIL, clave)));
    }

    private ResultActions renovar(String token) throws Exception {
        return mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(token)));
    }

    private ResultActions pedirVehiculos(String token) throws Exception {
        return mvc.perform(get("/api/vehicles").header("Authorization", "Bearer " + token));
    }
}
