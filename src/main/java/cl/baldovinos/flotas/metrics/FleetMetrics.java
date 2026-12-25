package cl.baldovinos.flotas.metrics;

import cl.baldovinos.flotas.alerts.AlertCreatedEvent;
import cl.baldovinos.flotas.telemetry.ReadingReceivedEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Cuenta lo que pasa en la flota, solo después del commit: un lote revertido no suma.
 * Las etiquetas tienen pocos valores fijos. Nunca la patente ni el id: cada valor distinto crea una serie nueva.
 */
@Component
class FleetMetrics {

    private final MeterRegistry registry;

    FleetMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @TransactionalEventListener
    public void onReading(ReadingReceivedEvent e) {
        registry.counter("flotas.lecturas", "resultado", e.nueva() ? "nueva" : "repetida").increment();
    }

    @TransactionalEventListener
    public void onAlert(AlertCreatedEvent e) {
        registry.counter("flotas.alertas", "tipo", e.alert().type().name()).increment();
    }
}
