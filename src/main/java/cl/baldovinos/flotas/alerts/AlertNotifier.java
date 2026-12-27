package cl.baldovinos.flotas.alerts;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Avisa solo cuando la alerta ya quedó guardada: si la transacción falla, no se envía nada. */
@Component
class AlertNotifier {

    private static final Logger log = LoggerFactory.getLogger(AlertNotifier.class);

    private final List<NotificationPort> canales;
    private final Duration pausa;
    private final MeterRegistry registry;
    // Una entrada por canal, vehículo y tipo: el tamaño lo limita la flota.
    private final Map<Freno, Instant> ultimos = new ConcurrentHashMap<>();

    AlertNotifier(List<NotificationPort> canales, @Value("${app.notifications.cooldown}") Duration pausa,
            MeterRegistry registry) {
        this.canales = canales;
        this.pausa = pausa;
        this.registry = registry;
    }

    @Async("avisos")
    @TransactionalEventListener
    public void onAlertCreated(AlertCreatedEvent event) {
        var alerta = event.alert();
        for (var canal : canales) {
            var freno = new Freno(canal, alerta.vehicleId(), alerta.type());
            var ahora = Instant.now();
            if (canal.limitado() && !permitir(freno, ahora)) {
                contar(canal, "frenado");
                continue;
            }
            try {
                canal.send(alerta);
                contar(canal, "enviado");
            } catch (RuntimeException e) {
                contar(canal, "fallido");
                // No llegó a nadie: el próximo aviso igual debe intentarlo.
                ultimos.remove(freno, ahora);
                // Un canal caído no debe dejar sin aviso a los demás.
                log.warn("Falló el aviso por {}: {}", canal.getClass().getSimpleName(), e.getMessage());
            }
        }
    }

    private void contar(NotificationPort canal, String resultado) {
        registry.counter("flotas.avisos", "canal", canal.getClass().getSimpleName(), "resultado", resultado).increment();
    }

    private boolean permitir(Freno freno, Instant ahora) {
        var permitido = new AtomicBoolean();
        ultimos.compute(freno, (clave, antes) -> {
            if (antes != null && antes.plus(pausa).isAfter(ahora)) {
                return antes;
            }
            permitido.set(true);
            return ahora;
        });
        return permitido.get();
    }

    private record Freno(NotificationPort canal, long vehicleId, Alert.Type tipo) {
    }
}
