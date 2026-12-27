package cl.baldovinos.flotas.live;

import cl.baldovinos.flotas.alerts.AlertAcknowledgedEvent;
import cl.baldovinos.flotas.alerts.AlertCreatedEvent;
import cl.baldovinos.flotas.alerts.AlertResponse;
import cl.baldovinos.flotas.telemetry.PositionRecordedEvent;
import java.time.Instant;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Envía posiciones y alertas a quien escucha: a los temas de toda la flota y al del vehículo, que es el que usa su conductor.
 * Solo después del commit: nadie recibe lo que no quedó guardado.
 */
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
        var texto = json.writeValueAsString(posicion);
        mensajes.convertAndSend("/topic/fleet", texto);
        mensajes.convertAndSend(temaPosiciones(e.vehicleId()), texto);
    }

    @TransactionalEventListener
    public void onAlerta(AlertCreatedEvent e) {
        enviar(e.alert());
    }

    /** La misma alerta por el mismo tema, ahora con acknowledgedAt: quien la mostraba la reemplaza por su id. */
    @TransactionalEventListener
    public void onReconocida(AlertAcknowledgedEvent e) {
        enviar(e.alert());
    }

    private void enviar(AlertResponse alerta) {
        var texto = json.writeValueAsString(alerta);
        mensajes.convertAndSend("/topic/alerts", texto);
        mensajes.convertAndSend(temaAlertas(alerta.vehicleId()), texto);
    }

    static String temaPosiciones(long vehicleId) {
        return "/topic/vehicles/" + vehicleId + "/positions";
    }

    static String temaAlertas(long vehicleId) {
        return "/topic/vehicles/" + vehicleId + "/alerts";
    }

    record Posicion(long vehicleId, String plate, double lat, double lng, double speedKmh, double heading,
            Instant recordedAt) {
    }
}
