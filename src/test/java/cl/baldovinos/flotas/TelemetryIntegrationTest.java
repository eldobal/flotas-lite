package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.alerts.AlertService;
import cl.baldovinos.flotas.geofences.GeofenceTransitionEvent;
import cl.baldovinos.flotas.geofences.GeofenceTransitionEvent.Type;
import cl.baldovinos.flotas.telemetry.PositionRecordedEvent;
import cl.baldovinos.flotas.telemetry.TelemetryService;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@RecordApplicationEvents
class TelemetryIntegrationTest extends IntegrationTest {

    private static final String T1 = "2026-12-22T14:00:00Z";
    private static final String T2 = "2026-12-22T15:00:00Z";

    @Autowired
    ApplicationEvents events;

    @Autowired
    TelemetryService telemetria;

    @Autowired
    AlertService alertas;

    @Autowired
    JdbcClient jdbc;

    private String token;

    @BeforeEach
    void iniciarSesion() throws Exception {
        token = loginToken();
    }

    @Test
    void unaLecturaGuardaLaUltimaPosicionYEmiteUnEvento() throws Exception {
        var vehiculo = crearVehiculo("TL-0001");

        enviar(vehiculo.key(), """
                {"lat":-33.4372,"lng":-70.6506,"speedKmh":42.5,"heading":90,"recordedAt":"%s"}
                """.formatted(T1))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber());

        mvc.perform(conToken(get("/api/vehicles/" + vehiculo.id())))
                .andExpect(jsonPath("$.lastPosition.lat").value(-33.4372))
                .andExpect(jsonPath("$.lastPosition.speedKmh").value(42.5));
        assertThat(events.stream(PositionRecordedEvent.class).count()).isEqualTo(1);
    }

    @Test
    void sinClaveConClaveAjenaOConVehiculoInactivoDa401() throws Exception {
        var vehiculo = crearVehiculo("TL-0002");

        enviar(null, POSICION).andExpect(status().isUnauthorized());
        enviar("clave-que-no-existe", POSICION).andExpect(status().isUnauthorized());

        mvc.perform(conToken(delete("/api/vehicles/" + vehiculo.id()))).andExpect(status().isNoContent());
        enviar(vehiculo.key(), POSICION).andExpect(status().isUnauthorized());
    }

    @Test
    void unaLecturaAntiguaNoPisaLaUltimaPosicion() throws Exception {
        var vehiculo = crearVehiculo("TL-0003");

        enviar(vehiculo.key(), posicion(T2, 10)).andExpect(status().isCreated());
        enviar(vehiculo.key(), posicion(T1, 99)).andExpect(status().isCreated());

        mvc.perform(conToken(get("/api/vehicles/" + vehiculo.id())))
                .andExpect(jsonPath("$.lastPosition.recordedAt").value(T2))
                .andExpect(jsonPath("$.lastPosition.speedKmh").value(10.0));
        mvc.perform(conToken(get("/api/vehicles/" + vehiculo.id() + "/positions")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].recordedAt").value(T2));
    }

    @Test
    void laRetencionBorraSoloLoAntiguoYConservaLaUltimaPosicion() throws Exception {
        var hace31 = posicion(Instant.now().minus(Duration.ofDays(31)).toString(), 10);
        var hace29 = posicion(Instant.now().minus(Duration.ofDays(29)).toString(), 20);
        var activo = crearVehiculo("TL-0031");
        var detenido = crearVehiculo("TL-0032");
        enviar(activo.key(), hace31).andExpect(status().isCreated());
        enviar(activo.key(), hace29).andExpect(status().isCreated());
        enviar(detenido.key(), hace31).andExpect(status().isCreated());

        telemetria.borrarAntiguas();

        mvc.perform(conToken(get("/api/vehicles/" + activo.id() + "/positions")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].speedKmh").value(20.0));
        mvc.perform(conToken(get("/api/vehicles/" + detenido.id() + "/positions")))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(conToken(get("/api/vehicles/" + detenido.id())))
                .andExpect(jsonPath("$.lastPosition.speedKmh").value(10.0));
    }

    @Test
    void elHistorialFiltraPorFechasYPaginaSinRepetirNiSaltar() throws Exception {
        var vehiculo = crearVehiculo("TL-0009");
        for (var hora : new String[] {T1, T2, "2026-12-22T15:00:01Z", "2026-12-22T15:00:02Z"}) {
            enviar(vehiculo.key(), posicion(hora, 10)).andExpect(status().isCreated());
        }
        var ruta = "/api/vehicles/" + vehiculo.id() + "/positions";

        var ids = new java.util.ArrayList<Integer>();
        var cursor = "";
        for (int pagina = 0; pagina < 3; pagina++) {
            var body = mvc.perform(conToken(get(ruta + "?limit=2" + cursor))).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            List<Integer> pagIds = JsonPath.read(body, "$[*].id");
            if (pagIds.isEmpty()) {
                break;
            }
            ids.addAll(pagIds);
            cursor = "&before=" + JsonPath.read(body, "$[-1].recordedAt") + "&beforeId=" + pagIds.getLast();
        }
        assertThat(ids).hasSize(4).doesNotHaveDuplicates();

        mvc.perform(conToken(get(ruta + "?from=" + T2))).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(conToken(get(ruta + "?to=" + T1))).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(conToken(get(ruta + "?from=" + T2 + "&to=" + T1))).andExpect(status().isBadRequest());
        mvc.perform(conToken(get(ruta + "?beforeId=1"))).andExpect(status().isBadRequest());
        mvc.perform(conToken(get(ruta + "?from=ayer"))).andExpect(status().isBadRequest());
    }

    @Test
    void unLoteSeGuardaEnOrdenYSiUnaLecturaFallaNoGuardaNada() throws Exception {
        var vehiculo = crearVehiculo("TL-0010");
        var ruta = "/api/vehicles/" + vehiculo.id();

        enviarLote(vehiculo.key(), posicion(T2, 80), posicion(T1, 10))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.saved").value(2));
        mvc.perform(conToken(get(ruta))).andExpect(jsonPath("$.lastPosition.recordedAt").value(T2));
        assertThat(events.stream(PositionRecordedEvent.class).count()).isEqualTo(2);

        enviarLote(vehiculo.key(), posicion(T2, 10), "{\"lat\":95,\"lng\":0,\"speedKmh\":1,\"heading\":1}")
                .andExpect(status().isBadRequest());
        enviarLote(vehiculo.key(), "{\"lat\":0,\"lng\":0,\"speedKmh\":1,\"heading\":1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.readings").exists());
        enviarLote(vehiculo.key()).andExpect(status().isBadRequest());
        enviarLote("clave-ajena", posicion(T1, 1)).andExpect(status().isUnauthorized());
        mvc.perform(conToken(get(ruta + "/positions"))).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void reenviarNoDuplicaLecturasNiEventos() throws Exception {
        var vehiculo = crearVehiculo("TL-0014");
        var otro = crearVehiculo("TL-0015");
        var historial = "/api/vehicles/" + vehiculo.id() + "/positions";

        // Con nanosegundos: PostgreSQL guarda microsegundos y debe reconocerla igual.
        var precisa = posicion("2026-12-22T14:00:00.123456789Z", 80);
        int id = JsonPath.read(enviar(vehiculo.key(), precisa).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        enviar(vehiculo.key(), precisa).andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id));

        // Un lote con una lectura repetida dentro, y luego el lote entero otra vez más una nueva.
        enviarLote(vehiculo.key(), posicion(T2, 10), posicion(T2, 20)).andExpect(jsonPath("$.saved").value(1));
        enviarLote(vehiculo.key(), posicion(T2, 10), posicion("2026-12-22T15:01:00Z", 10))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.saved").value(1));
        enviarLote(vehiculo.key(), posicion(T2, 10)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.saved").value(0));

        mvc.perform(conToken(get(historial))).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[1].speedKmh").value(10.0)); // vale la primera que llegó
        assertThat(events.stream(PositionRecordedEvent.class).count()).isEqualTo(3);

        // La misma hora en otro vehículo es otra lectura.
        enviarLote(otro.key(), posicion(T2, 10)).andExpect(jsonPath("$.saved").value(1));
    }

    private ResultActions enviarLote(String clave, String... lecturas) throws Exception {
        return mvc.perform(post("/api/telemetry/batch").header("X-Device-Key", clave)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"readings\":[" + String.join(",", lecturas) + "]}"));
    }

    @Test
    void losViajesSeCalculanDesdeElHistorial() throws Exception {
        var vehiculo = crearVehiculo("TL-0011");
        enviar(vehiculo.key(), posicion(T1, 40)).andExpect(status().isCreated());
        enviar(vehiculo.key(), """
                {"lat":-33.45,"lng":-70.65,"speedKmh":50,"heading":180,"recordedAt":"2026-12-22T14:01:00Z"}
                """).andExpect(status().isCreated()); // 1,1 km más al sur
        var ruta = "/api/vehicles/" + vehiculo.id() + "/trips";

        mvc.perform(conToken(get(ruta + "?from=" + T1 + "&to=" + T2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trips.length()").value(1))
                .andExpect(jsonPath("$.trips[0].maxSpeedKmh").value(50.0));
        mvc.perform(conToken(get(ruta + "?from=" + T2 + "&to=" + T1))).andExpect(status().isBadRequest());
        mvc.perform(conToken(get(ruta + "?from=2026-12-01T00:00:00Z&to=" + T1))).andExpect(status().isBadRequest());
        mvc.perform(conToken(get("/api/vehicles/999999/trips"))).andExpect(status().isNotFound());
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
    }

    @Test
    void cadaSilencioGeneraUnaSolaAlertaSinSenal() throws Exception {
        var callado = crearVehiculo("TL-0012");
        var nuevo = crearVehiculo("TL-0013");
        enviar(callado.key(), posicion(Instant.now().minus(Duration.ofMinutes(10)).toString(), 10))
                .andExpect(status().isCreated());

        alertas.revisarSenal(Instant.now());
        alertas.revisarSenal(Instant.now());
        assertThat(sinSenal(callado)).isEqualTo(1);
        assertThat(sinSenal(nuevo)).isZero(); // nunca envió nada

        // Vuelve a reportar y vuelve a callar.
        enviar(callado.key(), posicion(Instant.now().plusSeconds(1).toString(), 10)).andExpect(status().isCreated());
        alertas.revisarSenal(Instant.now());
        assertThat(sinSenal(callado)).isEqualTo(1);
        alertas.revisarSenal(Instant.now().plus(Duration.ofMinutes(10)));
        assertThat(sinSenal(callado)).isEqualTo(2);
    }

    @Test
    void trasReactivarElSilencioCuentaDesdeEseMomento() throws Exception {
        var vehiculo = crearVehiculo("TL-0016");
        var ahora = Instant.now();
        enviar(vehiculo.key(), posicion(ahora.minus(Duration.ofDays(7)).toString(), 10)).andExpect(status().isCreated());
        alertas.revisarSenal(ahora); // el silencio de antes de desactivarlo ya tiene su aviso
        assertThat(sinSenal(vehiculo)).isEqualTo(1);

        mvc.perform(conToken(delete("/api/vehicles/" + vehiculo.id()))).andExpect(status().isNoContent());
        mvc.perform(conToken(put("/api/vehicles/" + vehiculo.id())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"plate\":\"TL-0016\",\"name\":\"Camión\",\"speedLimitKmh\":60,\"active\":true}"))
                .andExpect(status().isOk());
        alertas.revisarSenal(Instant.now());
        assertThat(sinSenal(vehiculo)).isEqualTo(1);

        // Si sigue callado, avisa: el aviso anterior a reactivarlo no lo tapa.
        alertas.revisarSenal(Instant.now().plus(Duration.ofMinutes(6)));
        assertThat(jdbc.sql("select message from alerts where vehicle_id = ? order by id desc limit 1")
                .param(vehiculo.id()).query(String.class).single()).isEqualTo("TL-0016 sin señal hace 6 min");
        assertThat(sinSenal(vehiculo)).isEqualTo(2);
    }

    private long sinSenal(Vehiculo v) {
        return jdbc.sql("select count(*) from alerts where type = 'NO_SIGNAL' and vehicle_id = ?")
                .param(v.id()).query(Long.class).single();
    }

    @Test
    void datosImposiblesDevuelven400() throws Exception {
        var vehiculo = crearVehiculo("TL-0004");

        enviar(vehiculo.key(), """
                {"lat":95,"lng":-70.6,"speedKmh":10,"heading":360}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.lat").exists())
                .andExpect(jsonPath("$.errors.heading").exists());
        enviar(vehiculo.key(), posicion(Instant.now().plusSeconds(3600).toString(), 10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.recordedAt").exists());
    }

    @Test
    void elHistorialRequiereJwtYRespetaElLimite() throws Exception {
        var vehiculo = crearVehiculo("TL-0005");
        enviar(vehiculo.key(), posicion(T1, 10)).andExpect(status().isCreated());
        enviar(vehiculo.key(), posicion(T2, 20)).andExpect(status().isCreated());

        mvc.perform(get("/api/vehicles/" + vehiculo.id() + "/positions")).andExpect(status().isUnauthorized());
        mvc.perform(conToken(get("/api/vehicles/" + vehiculo.id() + "/positions?limit=1")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].speedKmh").value(20.0));
        mvc.perform(conToken(get("/api/vehicles/" + vehiculo.id() + "/positions?limit=0")))
                .andExpect(status().isBadRequest());
        mvc.perform(conToken(get("/api/vehicles/999999/positions"))).andExpect(status().isNotFound());
    }

    @Test
    void entrarYSalirDeUnaGeocercaEmiteUnEventoPorCruce() throws Exception {
        var vehiculo = crearVehiculo("TL-0006");
        crearGeocerca();

        enviar(vehiculo.key(), en(-33.60, "2026-12-22T14:00:00Z")).andExpect(status().isCreated()); // fuera
        assertThat(cruces()).isEmpty();
        enviar(vehiculo.key(), en(-33.45, "2026-12-22T14:01:00Z")).andExpect(status().isCreated()); // entra
        enviar(vehiculo.key(), en(-33.46, "2026-12-22T14:02:00Z")).andExpect(status().isCreated()); // sigue dentro
        assertThat(cruces()).containsExactly(Type.ENTER);
        enviar(vehiculo.key(), en(-33.60, "2026-12-22T14:00:30Z")).andExpect(status().isCreated()); // atrasada
        assertThat(cruces()).containsExactly(Type.ENTER);
        enviar(vehiculo.key(), en(-33.60, "2026-12-22T14:03:00Z")).andExpect(status().isCreated()); // sale
        assertThat(cruces()).containsExactly(Type.ENTER, Type.EXIT);
    }

    @Test
    void desactivarUnaGeocercaNoCuentaComoSalida() throws Exception {
        var vehiculo = crearVehiculo("TL-0007");
        var geocerca = crearGeocerca();
        enviar(vehiculo.key(), en(-33.45, T1)).andExpect(status().isCreated());

        mvc.perform(conToken(delete("/api/geofences/" + geocerca))).andExpect(status().isNoContent());
        enviar(vehiculo.key(), en(-33.45, T2)).andExpect(status().isCreated());

        assertThat(cruces()).containsExactly(Type.ENTER);
    }

    @Test
    void velocidadInfinitaYFechaDe1970DevuelvenBadRequest() throws Exception {
        var vehiculo = crearVehiculo("TL-0009");

        enviar(vehiculo.key(), """
                {"lat":-33.44,"lng":-70.65,"speedKmh":1e999,"heading":180}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.speedKmh").exists());
        enviar(vehiculo.key(), posicion("1970-01-01T00:00:00Z", 10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.recordedAt").exists());
    }

    private List<Type> cruces() {
        return events.stream(GeofenceTransitionEvent.class).map(GeofenceTransitionEvent::type).toList();
    }

    private static String en(double lat, String recordedAt) {
        return """
                {"lat":%s,"lng":-70.65,"speedKmh":10,"heading":180,"recordedAt":"%s"}
                """.formatted(lat, recordedAt);
    }

    private int crearGeocerca() throws Exception {
        var body = mvc.perform(conToken(post("/api/geofences")).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Bodega","area":{"type":"Polygon","coordinates":
                          [[[-70.7,-33.5],[-70.6,-33.5],[-70.6,-33.4],[-70.7,-33.4],[-70.7,-33.5]]]}}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private static final String POSICION = posicion(T1, 10);

    private static String posicion(String recordedAt, double speed) {
        return """
                {"lat":-33.44,"lng":-70.65,"speedKmh":%s,"heading":180,"recordedAt":"%s"}
                """.formatted(speed, recordedAt);
    }

    private record Vehiculo(int id, String key) {
    }

    private Vehiculo crearVehiculo(String placa) throws Exception {
        var body = mvc.perform(conToken(post("/api/vehicles")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plate\":\"%s\",\"name\":\"Camión\",\"speedLimitKmh\":60}".formatted(placa)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Vehiculo(JsonPath.read(body, "$.vehicle.id"), JsonPath.read(body, "$.deviceKey"));
    }

    private ResultActions enviar(String clave, String json) throws Exception {
        var request = post("/api/telemetry").contentType(MediaType.APPLICATION_JSON).content(json);
        if (clave != null) {
            request.header("X-Device-Key", clave);
        }
        return mvc.perform(request);
    }

    private MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }
}
