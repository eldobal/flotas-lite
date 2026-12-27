package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.alerts.Alert;
import cl.baldovinos.flotas.alerts.AlertCreatedEvent;
import cl.baldovinos.flotas.alerts.AlertResponse;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(OutputCaptureExtension.class)
class AlertIntegrationTest extends IntegrationTest {

    private static final double DENTRO = -33.45;
    private static final double FUERA = -33.60;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    PlatformTransactionManager transactions;

    private String token;
    private String clave;
    private int minuto;

    @BeforeEach
    void prepararVehiculo() throws Exception {
        token = loginToken();
        clave = JsonPath.read(crear("/api/vehicles", """
                {"plate":"AL-0001","name":"Camión","speedLimitKmh":60}
                """), "$.deviceKey");
    }

    @Test
    void entrarYSalirDeUnaGeocercaCreaUnaAlertaPorCruce() throws Exception {
        crearGeocerca(true, true);

        lectura(FUERA, 10);
        lectura(DENTRO, 10);
        lectura(DENTRO, 10);
        lectura(FUERA, 10);

        alertas("").andExpect(jsonPath("$[*].type", contains("GEOFENCE_EXIT", "GEOFENCE_ENTER")))
                .andExpect(jsonPath("$[1].message").value("AL-0001 entró a Bodega"))
                .andExpect(jsonPath("$[1].geofenceId").isNumber())
                .andExpect(jsonPath("$[1].lat").value(DENTRO));
    }

    @Test
    void elRuidoDelGpsEnElBordeNoRepiteAvisos() throws Exception {
        crearGeocerca(true, true);
        // Quieto sobre el borde norte (-33.4): unos metros a cada lado, a veces varias lecturas seguidas del mismo.
        double[] metros = {-3, 5, 4, -5, 6, 8, 3, -4, -2, 7, 5, 9, -6, 4, 2};
        for (double m : metros) {
            lectura(-33.4 + m / 111_000, 0);
        }
        alertas("").andExpect(jsonPath("$[*].type", contains("GEOFENCE_ENTER")));

        lectura(-33.4 + 60.0 / 111_000, 10); // a 60 metros: salió de verdad
        alertas("").andExpect(jsonPath("$[*].type", contains("GEOFENCE_EXIT", "GEOFENCE_ENTER")));
    }

    @Test
    void cadaGeocercaDecideQueCrucesAvisa() throws Exception {
        crearGeocerca(false, true);

        lectura(DENTRO, 10);
        lectura(FUERA, 10);

        alertas("").andExpect(jsonPath("$[*].type", contains("GEOFENCE_EXIT")));
    }

    @Test
    void elExcesoDeVelocidadAvisaUnaVezPorPlazo() throws Exception {
        lectura(FUERA, 60); // justo en el límite: no es exceso
        alertas("").andExpect(jsonPath("$.length()").value(0));

        lectura(FUERA, 82.5);
        lectura(FUERA, 90);
        alertas("").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("OVERSPEED"))
                .andExpect(jsonPath("$[0].message").value("AL-0001 va a 82,5 km/h (límite 60,0)"))
                .andExpect(jsonPath("$[0].geofenceId").value(nullValue()));

        // Vuelve a cruzar el límite de inmediato: dentro del plazo no genera otra alerta.
        lectura(FUERA, 50);
        lectura(FUERA, 70);
        alertas("").andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void unExcesoSostenidoVuelveAAvisarCada5Minutos() throws Exception {
        lectura(FUERA, 61);
        lectura(FUERA, 50);
        for (int i = 0; i < 4; i++) {
            lectura(FUERA, 150); // sin bajar del límite, hasta cumplir 5 minutos del primer aviso
        }

        alertas("").andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].message").value("AL-0001 va a 150,0 km/h (límite 60,0)"));
    }

    @Test
    void unLoteAtrasadoAvisaCadaExcesoConLaHoraEnQuePaso() throws Exception {
        crearGeocerca(true, true);
        var lecturas = """
                {"readings":[
                  {"lat":-33.60,"lng":-70.65,"speedKmh":100,"heading":0,"recordedAt":"2026-12-22T10:00:00Z"},
                  {"lat":-33.45,"lng":-70.65,"speedKmh":10,"heading":0,"recordedAt":"2026-12-22T11:00:00Z"},
                  {"lat":-33.45,"lng":-70.65,"speedKmh":130,"heading":0,"recordedAt":"2026-12-22T12:00:00Z"}]}
                """;
        mvc.perform(post("/api/telemetry/batch").header("X-Device-Key", clave)
                .contentType(MediaType.APPLICATION_JSON).content(lecturas)).andExpect(status().isCreated());

        alertas("").andExpect(jsonPath("$[*].type", contains("OVERSPEED", "GEOFENCE_ENTER", "OVERSPEED")))
                .andExpect(jsonPath("$[*].occurredAt",
                        contains("2026-12-22T12:00:00Z", "2026-12-22T11:00:00Z", "2026-12-22T10:00:00Z")));
    }

    @Test
    void reconocerVariasDeUnaVezConservaLaHoraDeLasYaVistas() throws Exception {
        crearGeocerca(true, true);
        lectura(FUERA, 10);
        lectura(DENTRO, 10);
        lectura(FUERA, 10); // entra y sale: dos alertas
        String body = alertas("?open=true").andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        int primera = JsonPath.read(body, "$[1].id");
        int segunda = JsonPath.read(body, "$[0].id");

        crear("/api/alerts/" + primera + "/acknowledge", "");
        String hora = horaDe(primera);

        mvc.perform(conToken(post("/api/alerts/acknowledge")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[%d,%d,999999]}".formatted(primera, segunda)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        alertas("?open=true").andExpect(jsonPath("$.length()").value(0));
        assertThat(horaDe(primera)).isEqualTo(hora);
    }

    private String horaDe(int id) throws Exception {
        String body = alertas("").andReturn().getResponse().getContentAsString();
        List<String> horas = JsonPath.read(body, "$[?(@.id == " + id + ")].acknowledgedAt");
        return horas.getFirst();
    }

    @Test
    void reconocerVariasSinIdsDa400() throws Exception {
        mvc.perform(conToken(post("/api/alerts/acknowledge")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unaLecturaAtrasadaNoCreaAlertas() throws Exception {
        crearGeocerca(true, true);
        minuto = 10;
        lectura(FUERA, 10);
        minuto = 5;
        lectura(DENTRO, 100);

        alertas("").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void reconocerUnaAlertaLaSacaDeLasAbiertasYRepetirloNoCambiaNada() throws Exception {
        lectura(FUERA, 82);
        int id = JsonPath.read(alertas("?open=true").andExpect(jsonPath("$.length()").value(1))
                .andReturn().getResponse().getContentAsString(), "$[0].id");

        String hora = JsonPath.read(crear("/api/alerts/" + id + "/acknowledge", ""), "$.acknowledgedAt");
        assertThat(hora).isNotNull();
        assertThat(JsonPath.<String>read(crear("/api/alerts/" + id + "/acknowledge", ""), "$.acknowledgedAt"))
                .isEqualTo(hora);

        alertas("?open=true").andExpect(jsonPath("$.length()").value(0));
        alertas("").andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void sinTokenDa401YSiNoExisteDa404() throws Exception {
        mvc.perform(get("/api/alerts")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/alerts/1/acknowledge")).andExpect(status().isUnauthorized());
        mvc.perform(conToken(post("/api/alerts/999999/acknowledge"))).andExpect(status().isNotFound());
        mvc.perform(conToken(get("/api/alerts?limit=0"))).andExpect(status().isBadRequest());
    }

    // El resto de los tests nunca confirma su transacción, así que aquí se usa una aparte.
    @Test
    void soloSeNotificaSiLaTransaccionSeConfirma(CapturedOutput consola) {
        var aparte = new TransactionTemplate(transactions);
        aparte.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        aparte.executeWithoutResult(tx -> {
            events.publishEvent(evento("alerta revertida"));
            tx.setRollbackOnly();
        });
        aparte.executeWithoutResult(tx -> {
            events.publishEvent(evento("alerta confirmada"));
            assertThat(consola).doesNotContain("alerta confirmada"); // todavía no hay commit
        });

        // El aviso sale en otro hilo.
        await().untilAsserted(() -> assertThat(consola).contains("[notificación] OVERSPEED — alerta confirmada"));
        assertThat(consola).doesNotContain("alerta revertida");
    }

    private static AlertCreatedEvent evento(String mensaje) {
        return new AlertCreatedEvent(new AlertResponse(1L, Alert.Type.OVERSPEED, 1, null, mensaje, 0, 0,
                Instant.now(), Instant.now(), null));
    }

    private void lectura(double lat, double velocidad) throws Exception {
        mvc.perform(post("/api/telemetry").header("X-Device-Key", clave).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"lat":%s,"lng":-70.65,"speedKmh":%s,"heading":0,"recordedAt":"2026-12-22T14:%02d:00Z"}
                        """.formatted(lat, velocidad, minuto++))).andExpect(status().isCreated());
    }

    private void crearGeocerca(boolean alEntrar, boolean alSalir) throws Exception {
        crear("/api/geofences", """
                {"name":"Bodega","alertOnEnter":%s,"alertOnExit":%s,"area":{"type":"Polygon","coordinates":
                  [[[-70.7,-33.5],[-70.6,-33.5],[-70.6,-33.4],[-70.7,-33.4],[-70.7,-33.5]]]}}
                """.formatted(alEntrar, alSalir));
    }

    private String crear(String url, String json) throws Exception {
        return mvc.perform(conToken(post(url)).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions alertas(String filtro) throws Exception {
        return mvc.perform(conToken(get("/api/alerts" + filtro))).andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }
}
