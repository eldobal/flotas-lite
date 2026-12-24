package cl.baldovinos.flotas.simulator;

import cl.baldovinos.flotas.common.InvalidDeviceKeyException;
import cl.baldovinos.flotas.telemetry.TelemetryRequest;
import cl.baldovinos.flotas.telemetry.TelemetryService;
import java.util.List;
import java.util.Random;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Mueve los vehículos de la demo. Envía cada lectura por el mismo TelemetryService que usa un GPS real. */
@Component
@Profile("demo")
class RouteSimulator {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RouteSimulator.class);

    private final TelemetryService telemetry;
    private final String clave;
    private final boolean enabled;
    private final double segundosPorTick;
    private final List<Simulado> vehiculos;

    RouteSimulator(TelemetryService telemetry, @Value("${app.simulator.enabled:true}") boolean enabled,
            @Value("${app.simulator.tick-ms:2000}") long tickMs, @Value("${app.demo.password:}") String clave) {
        this.telemetry = telemetry;
        this.clave = clave;
        this.enabled = enabled;
        this.segundosPorTick = tickMs / 1000.0;
        this.vehiculos = Routes.todas().stream()
                .map(r -> new Simulado(r.placa(), new SimulatedVehicle(r, new Random())))
                .toList();
    }

    @Scheduled(fixedRateString = "${app.simulator.tick-ms:2000}")
    void programado() {
        if (enabled) {
            tick();
        }
    }

    void tick() {
        for (var s : vehiculos) {
            var lectura = s.vehiculo().avanzar(segundosPorTick);
            try {
                telemetry.ingest(DemoKeys.claveDe(clave, s.placa()), new TelemetryRequest(lectura.lat(),
                        lectura.lng(), lectura.speedKmh(), lectura.heading(), null));
            } catch (InvalidDeviceKeyException e) {
                // Puede ser que el seeder aún no haya creado el vehículo; si la clave sigue mal, el aviso se repite.
                log.warn("Simulador: el vehículo {} rechazó su clave (¿DEMO_PASSWORD cambió sin reiniciar la base?)",
                        s.placa());
            }
        }
    }

    private record Simulado(String placa, SimulatedVehicle vehiculo) {
    }
}
