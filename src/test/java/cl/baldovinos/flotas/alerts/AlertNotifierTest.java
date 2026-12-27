package cl.baldovinos.flotas.alerts;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class AlertNotifierTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final List<AlertResponse> limitado = new ArrayList<>();
    private final List<AlertResponse> libre = new ArrayList<>();

    private final NotificationPort log = new NotificationPort() {
        public void send(AlertResponse alert) {
            libre.add(alert);
        }

        public boolean limitado() {
            return false;
        }
    };

    private static AlertCreatedEvent alerta(long vehiculo, Alert.Type tipo) {
        return new AlertCreatedEvent(
                new AlertResponse(1L, tipo, vehiculo, null, "aviso", 0, 0, Instant.now(), Instant.now(), null));
    }

    @Test
    void elFrenoEsPorVehiculoYTipoYNoAfectaAlLog() {
        var avisos = new AlertNotifier(List.of(limitado::add, log), Duration.ofMinutes(15), registry);

        avisos.onAlertCreated(alerta(1, Alert.Type.OVERSPEED));
        avisos.onAlertCreated(alerta(1, Alert.Type.OVERSPEED));
        avisos.onAlertCreated(alerta(1, Alert.Type.NO_SIGNAL));
        avisos.onAlertCreated(alerta(2, Alert.Type.OVERSPEED));

        assertThat(limitado).hasSize(3);
        assertThat(libre).hasSize(4);
        assertThat(avisos("frenado")).isEqualTo(1);
        assertThat(avisos("enviado")).isEqualTo(7);
    }

    @Test
    void unCanalQueFallaNoCortaLosDemas() {
        NotificationPort roto = a -> {
            throw new IllegalStateException("SMTP caído");
        };

        new AlertNotifier(List.of(roto, limitado::add), Duration.ZERO, registry)
                .onAlertCreated(alerta(1, Alert.Type.OVERSPEED));

        assertThat(limitado).hasSize(1);
        assertThat(avisos("fallido")).isEqualTo(1);
    }

    @Test
    void unEnvioFallidoNoFrenaElSiguiente() {
        var caido = new AtomicBoolean(true);
        NotificationPort correo = a -> {
            if (caido.get()) {
                throw new IllegalStateException("SMTP caído");
            }
            limitado.add(a);
        };
        var avisos = new AlertNotifier(List.of(correo), Duration.ofMinutes(15), registry);

        avisos.onAlertCreated(alerta(1, Alert.Type.OVERSPEED));
        caido.set(false);
        avisos.onAlertCreated(alerta(1, Alert.Type.OVERSPEED));
        avisos.onAlertCreated(alerta(1, Alert.Type.OVERSPEED));

        assertThat(limitado).hasSize(1);
        assertThat(avisos("frenado")).isEqualTo(1);
    }

    private double avisos(String resultado) {
        return registry.get("flotas.avisos").tag("resultado", resultado).counters().stream()
                .mapToDouble(c -> c.count()).sum();
    }
}
