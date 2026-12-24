package cl.baldovinos.flotas.live;

import java.io.IOException;
import java.time.Duration;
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

    private static final Duration SIN_AUTENTICAR = Duration.ofSeconds(30);

    private final Map<String, Conexion> abiertas = new ConcurrentHashMap<>();

    void abrir(WebSocketSession session) {
        abiertas.put(session.getId(), new Conexion(session, Instant.now()));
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
        cerrarVencidas(Instant.now());
    }

    /** Cierra las conexiones con el token vencido y las que nunca se autenticaron a tiempo. */
    void cerrarVencidas(Instant ahora) {
        for (var conexion : abiertas.values()) {
            boolean vencida = conexion.expira != null && !conexion.expira.isAfter(ahora);
            boolean sinAutenticar = conexion.expira == null && conexion.abierta.plus(SIN_AUTENTICAR).isBefore(ahora);
            if (vencida || sinAutenticar) {
                abiertas.remove(conexion.session.getId());
                try {
                    conexion.session.close(CloseStatus.POLICY_VIOLATION.withReason(
                            vencida ? "token vencido" : "sin autenticar"));
                } catch (IOException e) {
                    log.warn("No se pudo cerrar la sesión {}", conexion.session.getId(), e);
                }
            }
        }
    }

    private static final class Conexion {
        final WebSocketSession session;
        final Instant abierta;
        volatile Instant expira;

        Conexion(WebSocketSession session, Instant abierta) {
            this.session = session;
            this.abierta = abierta;
        }
    }
}
