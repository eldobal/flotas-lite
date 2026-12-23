package cl.baldovinos.flotas.live;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

/** Conexiones WebSocket abiertas, con la hora en que vence el token de cada una. */
@Component
public class LiveSessions {

    private static final Logger log = LoggerFactory.getLogger(LiveSessions.class);

    private final Map<String, Conexion> abiertas = new ConcurrentHashMap<>();

    void abrir(WebSocketSession session) {
        abiertas.put(session.getId(), new Conexion(session));
    }

    void cerrar(String sessionId) {
        abiertas.remove(sessionId);
    }

    /** Lo llama el interceptor al conectar, cuando el token ya fue validado. */
    public void venceEn(String sessionId, Instant expira) {
        var conexion = abiertas.get(sessionId);
        if (conexion != null) {
            conexion.expira = expira;
        }
    }

    // Revisa cada segundo: una conexión vencida se cierra como mucho un segundo tarde.
    @Scheduled(fixedDelay = 1000)
    void cerrarVencidas() {
        var ahora = Instant.now();
        for (var conexion : abiertas.values()) {
            if (conexion.expira != null && !conexion.expira.isAfter(ahora)) {
                abiertas.remove(conexion.session.getId());
                try {
                    conexion.session.close(CloseStatus.POLICY_VIOLATION.withReason("token vencido"));
                } catch (IOException e) {
                    log.warn("No se pudo cerrar la sesión {}", conexion.session.getId(), e);
                }
            }
        }
    }

    private static final class Conexion {
        final WebSocketSession session;
        volatile Instant expira;

        Conexion(WebSocketSession session) {
            this.session = session;
        }
    }
}
