package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.auth.RefreshTokenService;
import cl.baldovinos.flotas.auth.RefreshToken;
import cl.baldovinos.flotas.auth.RefreshTokenRepository;
import cl.baldovinos.flotas.common.RandomKeys;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class RefreshTokenIntegrationTest extends IntegrationTest {

    @Autowired
    RefreshTokenRepository tokens;

    @Autowired
    RefreshTokenService sesiones;

    private record Sesion(String accessToken, String refreshToken) {
    }

    @Test
    void renovarDaUnParNuevoYElViejoYaNoSirve() throws Exception {
        var inicial = login();

        var nueva = renovar(inicial.refreshToken());
        assertThat(nueva.refreshToken()).isNotEqualTo(inicial.refreshToken());

        // Pasado el plazo de reintento, usar el token viejo cierra toda la sesión: el nuevo tampoco sirve.
        usadoHace(31, inicial.refreshToken());
        pedirRenovacion(inicial.refreshToken()).andExpect(status().isUnauthorized());
        pedirRenovacion(nueva.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void siSePierdeLaRespuestaSePuedeReintentar() throws Exception {
        var inicial = login();
        renovar(inicial.refreshToken()); // Esta respuesta no llega a la app.
        usadoHace(20, inicial.refreshToken());

        var reintento = renovar(inicial.refreshToken());
        renovar(reintento.refreshToken());

        // Reintentar no alarga el plazo: sigue contando desde el primer uso.
        var usado = tokens.findByTokenHash(RandomKeys.hash(inicial.refreshToken())).orElseThrow().getUsedAt();
        assertThat(usado).isBefore(Instant.now().minusSeconds(19));
    }

    @Test
    void elAccessTokenNuevoSirveParaLaApi() throws Exception {
        var nueva = renovar(login().refreshToken());

        mvc.perform(get("/api/vehicles").header("Authorization", "Bearer " + nueva.accessToken()))
                .andExpect(status().isOk());
    }

    @Test
    void logoutCierraLaSesionYRepetirloNoEsError() throws Exception {
        var sesion = login();

        cerrar(sesion.refreshToken());
        pedirRenovacion(sesion.refreshToken()).andExpect(status().isUnauthorized());
        cerrar(sesion.refreshToken());
        cerrar("token-inventado");
    }

    @Test
    void tokensVencidosOInventadosDan401() throws Exception {
        crearUsuario();
        long userId = users.findByEmailIgnoreCase(EMAIL).orElseThrow().getId();
        var vencido = RandomKeys.generate();
        tokens.save(new RefreshToken(userId, RandomKeys.hash(vencido), UUID.randomUUID(), 0,
                Instant.now().minusSeconds(60)));

        pedirRenovacion(vencido).andExpect(status().isUnauthorized());
        pedirRenovacion(RandomKeys.generate()).andExpect(status().isUnauthorized());
    }

    /** Simula que el token se usó hace esos segundos. */
    private void usadoHace(int segundos, String token) {
        tokens.findByTokenHash(RandomKeys.hash(token)).orElseThrow().markUsed(Instant.now().minusSeconds(segundos));
    }

    private Sesion login() throws Exception {
        crearUsuario();
        var body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credenciales(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Sesion(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"));
    }

    private Sesion renovar(String token) throws Exception {
        var body = pedirRenovacion(token)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Sesion(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"));
    }

    private void cerrar(String token) throws Exception {
        mvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON).content(json(token)))
                .andExpect(status().isNoContent());
    }

    private ResultActions pedirRenovacion(String token) throws Exception {
        return mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(json(token)));
    }

    private static String json(String token) {
        return "{\"refreshToken\":\"%s\"}".formatted(token);
    }

    @Test
    void laLimpiezaBorraSoloLosTokensVencidos() throws Exception {
        var vigente = login().refreshToken();
        long userId = users.findByEmailIgnoreCase(EMAIL).orElseThrow().getId();
        var vencido = RandomKeys.hash(RandomKeys.generate());
        tokens.saveAndFlush(new RefreshToken(userId, vencido, UUID.randomUUID(), 0, Instant.now().minusSeconds(60)));

        sesiones.borrarVencidos();

        assertThat(tokens.findByTokenHash(vencido)).isEmpty();
        assertThat(tokens.findByTokenHash(RandomKeys.hash(vigente))).isPresent();
    }
}
