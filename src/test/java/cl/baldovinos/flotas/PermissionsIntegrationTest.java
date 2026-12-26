package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Qué puede hacer cada rol en la API REST. */
class PermissionsIntegrationTest extends IntegrationTest {

    private static final Set<String> PUBLICAS = Set.of("POST /api/auth/login", "POST /api/auth/refresh",
            "POST /api/auth/logout", "POST /api/telemetry", "POST /api/telemetry/batch");
    private static final Set<String> DEL_CONDUCTOR = Set.of("GET /api/vehicles", "GET /api/vehicles/{id}",
            "GET /api/vehicles/{id}/positions", "GET /api/vehicles/{id}/trips", "GET /api/alerts",
            "PUT /api/auth/password", "GET /api/auth/me");

    @Autowired
    JdbcClient jdbc;

    @Autowired
    EntityManager em;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping rutas;

    private long propio;
    private long ajeno;

    @BeforeEach
    void crearVehiculos() {
        propio = vehiculo("PM-0001", "a");
        ajeno = vehiculo("PM-0002", "b");
    }

    // Recorre las rutas reales: un endpoint nuevo que quede abierto al conductor por olvido hace fallar este test.
    @Test
    void elConductorRecibe403EnTodoLoQueNoEstaEnSuLista() throws Exception {
        var token = conductor(propio);
        var probadas = new ArrayList<String>();
        for (var info : rutas.getHandlerMethods().keySet()) {
            for (var ruta : info.getPatternValues()) {
                for (var metodo : info.getMethodsCondition().getMethods()) {
                    var nombre = metodo + " " + ruta;
                    if (!ruta.startsWith("/api/") || PUBLICAS.contains(nombre) || DEL_CONDUCTOR.contains(nombre)) {
                        continue;
                    }
                    // Con el id de su propio vehículo: ni siquiera ese lo puede editar.
                    var respuesta = mvc.perform(request(HttpMethod.valueOf(metodo.name()), ruta, variables(ruta))
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
                    assertThat(respuesta.getStatus()).as(nombre).isEqualTo(403);
                    assertThat(respuesta.getContentType()).as(nombre).startsWith("application/problem+json");
                    probadas.add(nombre);
                }
            }
        }
        assertThat(probadas).contains("POST /api/vehicles", "PUT /api/vehicles/{id}", "DELETE /api/vehicles/{id}",
                "POST /api/vehicles/{id}/device-key", "GET /api/geofences", "POST /api/geofences",
                "POST /api/alerts/{id}/acknowledge", "POST /api/alerts/acknowledge", "GET /api/users",
                "POST /api/users", "PUT /api/users/{id}", "PUT /api/users/{id}/password");
    }

    @Test
    void elConductorVeSuVehiculoYRecibe403EnCualquierOtro() throws Exception {
        var token = conductor(propio);
        pedir(token, "/api/vehicles").andExpect(status().isOk()).andExpect(jsonPath("$[*].plate", contains("PM-0001")));

        for (var ruta : new String[] {"/api/vehicles/%d", "/api/vehicles/%d/positions", "/api/vehicles/%d/trips"}) {
            pedir(token, ruta.formatted(propio)).andExpect(status().isOk());
            pedir(token, ruta.formatted(ajeno)).andExpect(status().isForbidden());
            // Igual que uno ajeno: la respuesta no revela qué ids existen.
            pedir(token, ruta.formatted(999_999_999L)).andExpect(status().isForbidden());
        }
    }

    @Test
    void elConductorSoloVeLasAlertasDeSuVehiculo() throws Exception {
        alerta(propio, "propia vista", "2026-12-20T10:00:00Z", true);
        alerta(propio, "propia abierta", "2026-12-20T11:00:00Z", false);
        alerta(ajeno, "ajena", "2026-12-20T12:00:00Z", false);
        var token = conductor(propio);

        pedir(token, "/api/alerts").andExpect(status().isOk())
                .andExpect(jsonPath("$[*].message", contains("propia abierta", "propia vista")));
        pedir(token, "/api/alerts?open=true").andExpect(jsonPath("$[*].message", contains("propia abierta")));
        // La ajena es más reciente: si se filtrara después del límite, esta lista saldría vacía.
        pedir(token, "/api/alerts?limit=1").andExpect(jsonPath("$[*].message", contains("propia abierta")));
    }

    @Test
    void unConductorSinVehiculoNoVeNada() throws Exception {
        alerta(ajeno, "ajena", "2026-12-20T12:00:00Z", false);
        var token = conductor(null);

        pedir(token, "/api/vehicles").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        pedir(token, "/api/alerts").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        pedir(token, "/api/alerts?open=true").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        pedir(token, "/api/vehicles/" + ajeno).andExpect(status().isForbidden());
    }

    @Test
    void cambiarElVehiculoAsignadoSeAplicaConElMismoToken() throws Exception {
        var token = conductor(propio);
        pedir(token, "/api/vehicles/" + propio).andExpect(status().isOk());
        pedir(token, "/api/auth/me").andExpect(status().isOk()).andExpect(jsonPath("$.vehicleId").value(propio));

        var usuario = users.findByEmailIgnoreCase("conductor@flotas.dev").orElseThrow();
        jdbc.sql("UPDATE users SET vehicle_id = ? WHERE id = ?").param(ajeno).param(usuario.getId()).update();
        em.clear();

        pedir(token, "/api/vehicles/" + propio).andExpect(status().isForbidden());
        pedir(token, "/api/vehicles/" + ajeno).andExpect(status().isOk());
        pedir(token, "/api/auth/me").andExpect(jsonPath("$.vehicleId").value(ajeno));
    }

    @Test
    void cadaUnoConsultaSuPropioAcceso() throws Exception {
        // Comparación estricta: la respuesta no debe traer nada más.
        pedir(conductor(null), "/api/auth/me").andExpect(status().isOk())
                .andExpect(content().json("{\"role\":\"DRIVER\",\"vehicleId\":null}", JsonCompareMode.STRICT));
        pedir(loginToken(), "/api/auth/me").andExpect(status().isOk())
                .andExpect(content().json("{\"role\":\"ADMIN\",\"vehicleId\":null}", JsonCompareMode.STRICT));
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void elAdministradorVeTodoYUnVehiculoInexistenteDa404() throws Exception {
        alerta(propio, "una", "2026-12-20T10:00:00Z", false);
        alerta(ajeno, "otra", "2026-12-20T12:00:00Z", false);
        var token = loginToken();

        pedir(token, "/api/vehicles").andExpect(jsonPath("$[*].plate", contains("PM-0001", "PM-0002")));
        pedir(token, "/api/alerts").andExpect(jsonPath("$[*].message", contains("otra", "una")));
        pedir(token, "/api/geofences").andExpect(status().isOk());
        pedir(token, "/api/vehicles/999999999").andExpect(status().isNotFound());
    }

    private Object[] variables(String ruta) {
        return ruta.contains("{") ? new Object[] {propio} : new Object[0];
    }

    private ResultActions pedir(String token, String ruta) throws Exception {
        return mvc.perform(get(ruta).header("Authorization", "Bearer " + token));
    }

    /** Crea un conductor, inicia sesión por la API real y devuelve su token. */
    private String conductor(Long vehiculo) throws Exception {
        var correo = "conductor@flotas.dev";
        jdbc.sql("INSERT INTO users (email, password_hash, name, role, vehicle_id) VALUES (?, ?, 'Conductor', 'DRIVER', ?)")
                .param(correo).param(encoder.encode(PASSWORD)).param(vehiculo).update();
        var body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(correo, PASSWORD))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private long vehiculo(String placa, String letra) {
        return jdbc.sql("""
                INSERT INTO vehicles (plate, name, device_key_hash, speed_limit_kmh) VALUES (?, 'Prueba', ?, 60)
                RETURNING id
                """).param(placa).param(letra.repeat(64)).query(Long.class).single();
    }

    private void alerta(long vehiculo, String mensaje, String hora, boolean vista) {
        jdbc.sql("""
                INSERT INTO alerts (type, vehicle_id, message, lat, lng, created_at, acknowledged_at)
                VALUES ('OVERSPEED', ?, ?, -33.4, -70.6, cast(? as timestamptz), cast(? as timestamptz))
                """).param(vehiculo).param(mensaje).param(hora).param(vista ? hora : null).update();
    }
}
