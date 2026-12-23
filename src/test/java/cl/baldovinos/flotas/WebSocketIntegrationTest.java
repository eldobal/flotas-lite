package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Type;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

class WebSocketIntegrationTest extends IntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    SimpMessagingTemplate mensajes;

    @Test
    void conTokenSeConectaYRecibeLosMensajesDelTema() throws Exception {
        var cliente = clienteStomp();
        var recibidos = new LinkedBlockingQueue<String>();
        var cabeceras = new StompHeaders();
        cabeceras.add("Authorization", "Bearer " + loginToken());

        var sesion = cliente.connectAsync(url(), new WebSocketHttpHeaders(), cabeceras,
                new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
        sesion.subscribe("/topic/fleet", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                recibidos.add((String) payload);
            }
        });

        // La suscripción llega al broker de forma asíncrona: se reenvía hasta que llegue.
        String recibido = null;
        for (int i = 0; i < 25 && recibido == null; i++) {
            mensajes.convertAndSend("/topic/fleet", "posicion");
            recibido = recibidos.poll(200, TimeUnit.MILLISECONDS);
        }
        assertThat(recibido).isEqualTo("posicion");
        sesion.disconnect();
    }

    @Test
    void sinTokenOConTokenInvalidoLaConexionNoSeEstablece() {
        assertNoConecta(new StompHeaders());
        var conTokenFalso = new StompHeaders();
        conTokenFalso.add("Authorization", "Bearer basura");
        assertNoConecta(conTokenFalso);
    }

    private void assertNoConecta(StompHeaders cabeceras) {
        var futura = clienteStomp().connectAsync(url(), new WebSocketHttpHeaders(), cabeceras,
                new StompSessionHandlerAdapter() {});
        assertThatThrownBy(() -> futura.get(5, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class);
    }

    private WebSocketStompClient clienteStomp() {
        var cliente = new WebSocketStompClient(new StandardWebSocketClient());
        cliente.setMessageConverter(new StringMessageConverter());
        return cliente;
    }

    private String url() {
        return "ws://localhost:" + port + "/ws";
    }
}
