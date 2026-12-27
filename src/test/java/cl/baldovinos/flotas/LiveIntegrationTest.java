package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.alerts.Alert;
import cl.baldovinos.flotas.alerts.AlertCreatedEvent;
import cl.baldovinos.flotas.alerts.AlertResponse;
import cl.baldovinos.flotas.auth.AccessChangedEvent;
import cl.baldovinos.flotas.telemetry.PositionRecordedEvent;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

class LiveIntegrationTest extends IntegrationTest {

    private static final String CONDUCTOR = "conductor@flotas.dev";
    private static final Instant HORA = Instant.parse("2026-12-22T14:00:00Z");

    @LocalServerPort
    int port;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    PlatformTransactionManager transacciones;

    @Autowired
    JdbcClient jdbc;

    private long propio;
    private long ajeno;

    // El WebSocket corre en otro hilo: solo ve al usuario si está confirmado en la base.
    @BeforeTransaction
    void guardarUsuario() {
        crearUsuario();
        propio = vehiculo("LV-1001", "a");
        ajeno = vehiculo("LV-1002", "b");
        jdbc.sql("INSERT INTO users (email, password_hash, name, role, vehicle_id) VALUES (?, 'x', 'C', 'DRIVER', ?)")
                .param(CONDUCTOR).param(propio).update();
    }

    @AfterTransaction
    void borrarUsuario() {
        users.delete(users.findByEmailIgnoreCase(EMAIL).orElseThrow());
        users.delete(users.findByEmailIgnoreCase(CONDUCTOR).orElseThrow());
        jdbc.sql("DELETE FROM vehicles WHERE plate IN ('LV-1001', 'LV-1002')").update();
    }

    @Test
    void laPosicionConfirmadaLlegaAlTemaDeFlota() throws Exception {
        var sesion = conectar(loginToken());
        var recibidos = suscribir(sesion, "/topic/fleet");

        var mensaje = primerMensaje(recibidos, posicion("LV-0001"));

        assertThat(mensaje).contains("\"plate\":\"LV-0001\"").contains("\"speedKmh\":42.5");
        sesion.disconnect();
    }

    @Test
    void unaPosicionRevertidaNoSeEnvia() throws Exception {
        var sesion = conectar(loginToken());
        var recibidos = suscribir(sesion, "/topic/fleet");

        publicar(posicion("LV-0009"), true);
        // Si la revertida se hubiera enviado, llegaría antes que esta.
        var mensaje = primerMensaje(recibidos, posicion("LV-0001"));

        assertThat(mensaje).contains("LV-0001");
        sesion.disconnect();
    }

    @Test
    void unClienteNoPuedeEnviarMensajesAlTema() throws Exception {
        var escucha = conectar(loginToken());
        var recibidos = suscribir(escucha, "/topic/fleet");
        var emisor = conectar(loginToken());

        emisor.send("/topic/fleet", "falso");
        // Si el envío falso hubiera llegado, sería el primer mensaje.
        var mensaje = primerMensaje(recibidos, posicion("LV-0001"));

        assertThat(mensaje).contains("LV-0001").doesNotContain("falso");
        escucha.disconnect();
    }

    @Test
    void laConexionSeCierraCuandoVenceElToken() throws Exception {
        var sesion = conectar(firmar(claims(Instant.now(), Instant.now().plusSeconds(3)).build()));

        long limite = System.currentTimeMillis() + 10_000;
        while (sesion.isConnected() && System.currentTimeMillis() < limite) {
            Thread.sleep(200);
        }

        assertThat(sesion.isConnected()).isFalse();
    }

    @Test
    void elConductorRecibeSoloLoDeSuVehiculo() throws Exception {
        var sesion = conectar(tokenDelConductor());
        var posiciones = suscribir(sesion, "/topic/vehicles/" + propio + "/positions");
        var alertas = suscribir(sesion, "/topic/vehicles/" + propio + "/alerts");

        assertThat(primerMensaje(posiciones, posicion(propio, "LV-1001"))).contains("LV-1001");
        assertThat(primerMensaje(alertas, alerta(propio, "propia"))).contains("propia");

        // Ya suscrito: lo ajeno llegaría antes que lo propio, porque los mensajes conservan el orden.
        publicar(posicion(ajeno, "LV-1002"), false);
        publicar(alerta(ajeno, "ajena"), false);
        publicar(posicion(propio, "LV-FIN"), false);
        publicar(alerta(propio, "fin"), false);
        assertThat(hasta(posiciones, "LV-FIN")).noneMatch(m -> m.contains("LV-1002"));
        assertThat(hasta(alertas, "fin")).noneMatch(m -> m.contains("ajena"));
        sesion.disconnect();
    }

    @Test
    void reconocerUnaAlertaSeAvisaEnVivoUnaSolaVez() throws Exception {
        long id = transaccionNueva().execute(tx -> jdbc.sql("""
                INSERT INTO alerts (type, vehicle_id, message, lat, lng) VALUES ('OVERSPEED', ?, 'rápido', 0, 0)
                RETURNING id
                """).param(propio).query(Long.class).single());
        try {
            var sesion = conectar(tokenDelConductor());
            var alertas = suscribir(sesion, "/topic/vehicles/" + propio + "/alerts");
            assertThat(primerMensaje(alertas, alerta(propio, "lista"))).isNotNull();

            reconocer(id);
            reconocer(id); // ya estaba reconocida: no se repite
            publicar(alerta(propio, "fin"), false);

            assertThat(hasta(alertas, "fin")).filteredOn(m -> m.contains("rápido")).singleElement().asString()
                    .contains("\"id\":" + id).doesNotContain("\"acknowledgedAt\":null");
            sesion.disconnect();
        } finally {
            enOtraTransaccion(() -> jdbc.sql("DELETE FROM alerts WHERE id = ?").param(id).update());
        }
    }

    private void reconocer(long id) {
        enviar(post("/api/alerts/" + id + "/acknowledge"));
    }

    @Test
    void elConductorNoPuedeEscucharOtrosTemasNiUsarComodines() throws Exception {
        for (var tema : List.of("/topic/fleet", "/topic/alerts", "/topic/**", "/topic/vehicles/**",
                "/topic/vehicles/*/positions", "/topic/vehicles/" + propio + "/*",
                "/topic/vehicles/" + ajeno + "/positions", "/topic/vehicles/" + ajeno + "/alerts")) {
            var sesion = conectar(tokenDelConductor());
            suscribir(sesion, tema);
            assertThat(seCierra(sesion)).as(tema).isTrue();
        }
    }

    @Test
    void sinVehiculoOTrasPerderloLaSuscripcionSeRechaza() throws Exception {
        var sesion = conectar(tokenDelConductor());

        // Cambia después de conectar y sin aviso: la suscripción consulta la base otra vez.
        enOtraTransaccion(() -> jdbc.sql("UPDATE users SET vehicle_id = NULL WHERE email = ?").param(CONDUCTOR).update());
        suscribir(sesion, "/topic/vehicles/" + propio + "/positions");

        assertThat(seCierra(sesion)).isTrue();
    }

    @Test
    void alCambiarElAccesoSeCierranSoloLasConexionesDeEseUsuario() throws Exception {
        var conductor = conectar(tokenDelConductor());
        var administrador = conectar(loginToken());
        long id = users.findByEmailIgnoreCase(CONDUCTOR).orElseThrow().getId();

        publicar(new AccessChangedEvent(id), true);
        Thread.sleep(300);
        assertThat(conductor.isConnected()).as("un cambio revertido no cierra nada").isTrue();

        publicar(new AccessChangedEvent(id), false);
        assertThat(seCierra(conductor)).isTrue();
        assertThat(administrador.isConnected()).isTrue();
        administrador.disconnect();
    }

    @Test
    void editarAUnConductorPorLaApiCierraSuConexionSoloSiCambiaSuAcceso() throws Exception {
        long id = users.findByEmailIgnoreCase(CONDUCTOR).orElseThrow().getId();
        var sesion = conectar(tokenDelConductor());

        poner("/api/users/" + id, "{\"name\":\"Otro\",\"role\":\"DRIVER\",\"vehicleId\":%d,\"active\":true}"
                .formatted(propio));
        Thread.sleep(300);
        assertThat(sesion.isConnected()).as("cambiar el nombre no cierra nada").isTrue();

        poner("/api/users/" + id, "{\"name\":\"Otro\",\"role\":\"DRIVER\",\"vehicleId\":%d,\"active\":true}"
                .formatted(ajeno));
        assertThat(seCierra(sesion)).as("cambio de vehículo").isTrue();

        var otra = conectar(tokenDelConductor());
        poner("/api/users/" + id + "/password", "{\"password\":\"otra-clave-de-prueba\"}");
        assertThat(seCierra(otra)).as("cambio de clave").isTrue();
    }

    private void poner(String ruta, String json) {
        enviar(put(ruta).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Envía como administrador en una transacción que confirma: la del test se revierte y no avisaría. */
    private void enviar(MockHttpServletRequestBuilder peticion) {
        var token = firmar(claims(Instant.now(), Instant.now().plusSeconds(600)).build());
        enOtraTransaccion(() -> {
            try {
                mvc.perform(peticion.header("Authorization", "Bearer " + token))
                        .andExpect(status().is2xxSuccessful());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private String tokenDelConductor() {
        return firmar(claims(CONDUCTOR, Instant.now(), Instant.now().plusSeconds(600)).build());
    }

    private static boolean seCierra(StompSession sesion) throws InterruptedException {
        for (int i = 0; i < 50 && sesion.isConnected(); i++) {
            Thread.sleep(100);
        }
        return !sesion.isConnected();
    }

    /** Los mensajes recibidos hasta el que contiene ese texto, incluido. Falla si no llega. */
    private static List<String> hasta(LinkedBlockingQueue<String> cola, String texto) throws InterruptedException {
        var recibidos = new ArrayList<String>();
        do {
            var mensaje = cola.poll(5, TimeUnit.SECONDS);
            assertThat(mensaje).as("no llegó " + texto).isNotNull();
            recibidos.add(mensaje);
        } while (!recibidos.getLast().contains(texto));
        return recibidos;
    }

    private long vehiculo(String placa, String letra) {
        return jdbc.sql("""
                INSERT INTO vehicles (plate, name, device_key_hash, speed_limit_kmh) VALUES (?, 'Prueba', ?, 60)
                RETURNING id
                """).param(placa).param(letra.repeat(64)).query(Long.class).single();
    }

    private static AlertCreatedEvent alerta(long vehiculo, String mensaje) {
        return new AlertCreatedEvent(new AlertResponse(1L, Alert.Type.OVERSPEED, vehiculo, null, mensaje,
                -33.45, -70.65, HORA, HORA, null));
    }

    private static PositionRecordedEvent posicion(String placa) {
        return posicion(1L, placa);
    }

    private static PositionRecordedEvent posicion(long vehiculo, String placa) {
        return new PositionRecordedEvent(vehiculo, placa, -33.45, -70.65, 42.5, 90, HORA);
    }

    /** Publica en una transacción propia, que sí confirma (o revierte) y dispara el envío después del commit. */
    private void publicar(Object evento, boolean revertir) {
        transaccionNueva().executeWithoutResult(tx -> {
            events.publishEvent(evento);
            if (revertir) {
                tx.setRollbackOnly();
            }
        });
    }

    private void enOtraTransaccion(Runnable cambio) {
        transaccionNueva().executeWithoutResult(tx -> cambio.run());
    }

    private TransactionTemplate transaccionNueva() {
        var plantilla = new TransactionTemplate(transacciones);
        plantilla.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return plantilla;
    }

    /** La suscripción llega al broker de forma asíncrona: se repite hasta que llegue un mensaje. */
    private String primerMensaje(LinkedBlockingQueue<String> cola, Object evento)
            throws InterruptedException {
        for (int i = 0; i < 25; i++) {
            publicar(evento, false);
            var mensaje = cola.poll(200, TimeUnit.MILLISECONDS);
            if (mensaje != null) {
                return mensaje;
            }
        }
        return null;
    }

    private StompSession conectar(String token) throws Exception {
        var cliente = new WebSocketStompClient(new StandardWebSocketClient());
        cliente.setMessageConverter(new StringMessageConverter());
        var cabeceras = new StompHeaders();
        cabeceras.add("Authorization", "Bearer " + token);
        return cliente.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), cabeceras,
                new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
    }

    private LinkedBlockingQueue<String> suscribir(StompSession sesion, String tema) {
        var cola = new LinkedBlockingQueue<String>();
        sesion.subscribe(tema, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                cola.add((String) payload);
            }
        });
        return cola;
    }
}
