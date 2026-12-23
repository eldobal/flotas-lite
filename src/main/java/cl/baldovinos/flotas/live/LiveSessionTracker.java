package cl.baldovinos.flotas.live;

import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

/** Se entera de cada conexión y de cada cierre, para poder cerrar la conexión cuando venza su token. */
public class LiveSessionTracker extends WebSocketHandlerDecorator {

    private final LiveSessions sessions;

    public LiveSessionTracker(WebSocketHandler delegate, LiveSessions sessions) {
        super(delegate);
        this.sessions = sessions;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        sessions.abrir(session);
        super.afterConnectionEstablished(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        sessions.cerrar(session.getId());
        super.afterConnectionClosed(session, status);
    }
}
