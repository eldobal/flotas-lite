package cl.baldovinos.flotas.live;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

class LiveSessionsTest {

    @Test
    void unaConexionSinAutenticarSeCierraA30Segundos() throws Exception {
        var sessions = new LiveSessions();
        var sesion = mock(WebSocketSession.class);
        when(sesion.getId()).thenReturn("a");
        sessions.abrir(sesion);

        sessions.cerrarVencidas(Instant.now().plusSeconds(10));
        verify(sesion, never()).close(any(CloseStatus.class));

        sessions.cerrarVencidas(Instant.now().plusSeconds(31));
        verify(sesion).close(any(CloseStatus.class));
    }

    @Test
    void unaConexionConTokenVencidoSeCierra() throws Exception {
        var sessions = new LiveSessions();
        var sesion = mock(WebSocketSession.class);
        when(sesion.getId()).thenReturn("b");
        sessions.abrir(sesion);
        sessions.autenticada("b", 1, Instant.now().minusSeconds(1));

        sessions.cerrarVencidas(Instant.now());

        verify(sesion).close(any(CloseStatus.class));
    }
}
