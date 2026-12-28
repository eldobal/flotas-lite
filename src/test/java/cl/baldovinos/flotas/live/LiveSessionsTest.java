package cl.baldovinos.flotas.live;

import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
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

    @Test
    void siUnaConexionNoSePuedeCerrarLasDemasSeCierranIgual() throws Exception {
        var sessions = new LiveSessions();
        var rota = mock(WebSocketSession.class);
        var sana = mock(WebSocketSession.class);
        when(rota.getId()).thenReturn("a");
        when(sana.getId()).thenReturn("b");
        doThrow(new IOException("red caída")).when(rota).close(any(CloseStatus.class));
        sessions.abrir(rota);
        sessions.abrir(sana);

        sessions.cerrarVencidas(Instant.now().plusSeconds(31));

        verify(rota).close(any(CloseStatus.class));
        verify(sana).close(any(CloseStatus.class));
    }

    @Test
    void autenticarUnaConexionYaCerradaNoLaRevive() throws Exception {
        var sessions = new LiveSessions();
        var sesion = mock(WebSocketSession.class);
        when(sesion.getId()).thenReturn("c");
        sessions.abrir(sesion);
        sessions.cerrar("c");

        sessions.autenticada("c", 1, Instant.now().minusSeconds(1));
        sessions.cerrarVencidas(Instant.now().plusSeconds(60));

        verify(sesion, never()).close(any(CloseStatus.class));
    }
}
