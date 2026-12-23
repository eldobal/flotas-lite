package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;

import cl.baldovinos.flotas.telemetry.PositionRecordedEvent;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

class LiveIntegrationTest extends IntegrationTest {

    private static final Instant HORA = Instant.parse("2026-12-22T14:00:00Z");

    @LocalServerPort
    int port;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    PlatformTransactionManager transacciones;

    @Autowired
    JwtEncoder jwtEncoder;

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
        var sesion = conectar(tokenQueVence(Instant.now().plusSeconds(3)));

        long limite = System.currentTimeMillis() + 10_000;
        while (sesion.isConnected() && System.currentTimeMillis() < limite) {
            Thread.sleep(200);
        }

        assertThat(sesion.isConnected()).isFalse();
    }

    private static PositionRecordedEvent posicion(String placa) {
        return new PositionRecordedEvent(1L, placa, -33.45, -70.65, 42.5, 90, HORA);
    }

    /** Publica en una transacción propia, que sí confirma (o revierte) y dispara el envío después del commit. */
    private void publicar(PositionRecordedEvent evento, boolean revertir) {
        var plantilla = new TransactionTemplate(transacciones);
        plantilla.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        plantilla.executeWithoutResult(tx -> {
            events.publishEvent(evento);
            if (revertir) {
                tx.setRollbackOnly();
            }
        });
    }

    /** La suscripción llega al broker de forma asíncrona: se repite hasta que llegue un mensaje. */
    private String primerMensaje(LinkedBlockingQueue<String> cola, PositionRecordedEvent evento)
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

    private String tokenQueVence(Instant expira) {
        var claims = JwtClaimsSet.builder().subject(EMAIL).issuedAt(Instant.now()).expiresAt(expira).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
