package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.common.RandomKeys;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class VehicleIntegrationTest extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    EntityManager entityManager;

    private String token;

    @BeforeEach
    void iniciarSesion() throws Exception {
        token = loginToken();
    }

    @Test
    void elAltaEntregaLaClaveUnaSolaVezYGuardaSoloSuHash() throws Exception {
        var body = send(post("/api/vehicles"), """
                {"plate":" ab-1234 ","name":"Camión","speedLimitKmh":60}
                """)
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.vehicle.plate").value("AB-1234"))
                .andExpect(jsonPath("$.vehicle.active").value(true))
                .andReturn().getResponse().getContentAsString();
        String key = JsonPath.read(body, "$.deviceKey");
        int id = JsonPath.read(body, "$.vehicle.id");

        var stored = jdbc.sql("SELECT device_key_hash FROM vehicles WHERE id = ?")
                .param(id).query(String.class).single();
        assertThat(stored).isEqualTo(RandomKeys.hash(key)).isNotEqualTo(key);

        for (var url : new String[] {"/api/vehicles", "/api/vehicles/" + id}) {
            var read = mvc.perform(conToken(get(url))).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(read).contains("AB-1234").doesNotContain(key, stored, "deviceKey");
        }
    }

    @Test
    void eliminarDesactivaSinBorrarYSePuedeReactivar() throws Exception {
        int id = create("CD-1234");

        mvc.perform(conToken(delete("/api/vehicles/" + id))).andExpect(status().isNoContent());
        mvc.perform(conToken(get("/api/vehicles/" + id))).andExpect(jsonPath("$.active").value(false));

        // Se consulta la base: la fila sigue ahí (Hibernate envía antes el cambio pendiente).
        entityManager.flush();
        assertThat(jdbc.sql("SELECT active FROM vehicles WHERE id = ?").param(id)
                .query(Boolean.class).single()).isFalse();

        send(put("/api/vehicles/" + id), """
                {"plate":"CD-1234","name":"Furgón","speedLimitKmh":70,"active":true}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Furgón"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void losDatosInvalidosDevuelven400ConElCampo() throws Exception {
        send(post("/api/vehicles"), """
                {"plate":"x","name":" "}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.plate").exists())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.speedLimitKmh").exists());
        send(post("/api/vehicles"), "{no es json").andExpect(status().isBadRequest());
    }

    @Test
    void unVehiculoInexistenteDevuelve404() throws Exception {
        mvc.perform(conToken(get("/api/vehicles/999999"))).andExpect(status().isNotFound());
        mvc.perform(conToken(delete("/api/vehicles/999999"))).andExpect(status().isNotFound());
    }

    // El error de PostgreSQL aborta la transacción del test: la petición que falla va al final.
    @Test
    void crearUnaPatenteRepetidaDevuelve409() throws Exception {
        create("EF-1234");

        send(post("/api/vehicles"), """
                {"plate":"ef-1234","name":"Otro","speedLimitKmh":50}
                """).andExpect(status().isConflict());
    }

    @Test
    void cambiarAUnaPatenteRepetidaDevuelve409() throws Exception {
        create("GH-1234");
        int other = create("IJ-1234");

        send(put("/api/vehicles/" + other), """
                {"plate":"gh-1234","name":"Otro","speedLimitKmh":50,"active":true}
                """).andExpect(status().isConflict());
    }

    @Test
    void unLimiteDeVelocidadInfinitoDevuelve400() throws Exception {
        send(post("/api/vehicles"),
                "{\"plate\":\"INF-0001\",\"name\":\"Prueba\",\"speedLimitKmh\":1e999}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.limiteRazonable").exists());
    }

    @Test
    void regenerarLaClaveInvalidaLaAnteriorYSoloLaNuevaSirve() throws Exception {
        var body = send(post("/api/vehicles"),
                "{\"plate\":\"RK-0001\",\"name\":\"Prueba\",\"speedLimitKmh\":50}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String vieja = JsonPath.read(body, "$.deviceKey");
        int id = JsonPath.read(body, "$.vehicle.id");
        String lectura = """
                {"lat":-33.45,"lng":-70.65,"speedKmh":10,"heading":0}
                """;

        var nueva = mvc.perform(conToken(post("/api/vehicles/" + id + "/device-key")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle.id").value(id))
                .andReturn().getResponse().getContentAsString();
        String key = JsonPath.read(nueva, "$.deviceKey");
        assertThat(key).isNotEqualTo(vieja);
        assertThat(nueva).doesNotContain(vieja);

        entityManager.flush(); // Hibernate envía el cambio al final; sin esto, JDBC leería el hash anterior.
        var stored = jdbc.sql("SELECT device_key_hash FROM vehicles WHERE id = ?")
                .param(id).query(String.class).single();
        assertThat(stored).isEqualTo(RandomKeys.hash(key)).isNotEqualTo(RandomKeys.hash(vieja));

        mvc.perform(post("/api/telemetry").header("X-Device-Key", vieja)
                        .contentType(MediaType.APPLICATION_JSON).content(lectura))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/telemetry").header("X-Device-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(lectura))
                .andExpect(status().isCreated());

        mvc.perform(conToken(post("/api/vehicles/999999/device-key"))).andExpect(status().isNotFound());
    }

    private int create(String plate) throws Exception {
        var body = send(post("/api/vehicles"),
                "{\"plate\":\"%s\",\"name\":\"Prueba\",\"speedLimitKmh\":50}".formatted(plate))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.vehicle.id");
    }

    private MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(conToken(request).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
