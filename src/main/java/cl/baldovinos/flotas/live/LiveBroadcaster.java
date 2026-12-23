package cl.baldovinos.flotas.live;

import cl.baldovinos.flotas.alerts.AlertCreatedEvent;
import cl.baldovinos.flotas.telemetry.PositionRecordedEvent;
import java.time.Instant;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/** Envía posiciones y alertas a quien escucha. Solo después del commit: nadie recibe lo que no quedó guardado. */
@Component
class LiveBroadcaster {

    private final SimpMessagingTemplate mensajes;
    private final JsonMapper json;

    LiveBroadcaster(SimpMessagingTemplate mensajes, JsonMapper json) {
        this.mensajes = mensajes;
        this.json = json;
    }

    @TransactionalEventListener
    public void onPosicion(PositionRecordedEvent e) {
        var posicion = new Posicion(e.vehicleId(), e.plate(), e.lat(), e.lng(), e.speedKmh(), e.heading(),
                e.recordedAt());
        mensajes.convertAndSend("/topic/fleet", json.writeValueAsString(posicion));
    }

    @TransactionalEventListener
    public void onAlerta(AlertCreatedEvent e) {
        mensajes.convertAndSend("/topic/alerts", json.writeValueAsString(e.alert()));
    }

    record Posicion(long vehicleId, String plate, double lat, double lng, double speedKmh, double heading,
            Instant recordedAt) {
    }
}
