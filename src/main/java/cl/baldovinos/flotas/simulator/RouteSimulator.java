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

    private final TelemetryService telemetry;
    private final boolean enabled;
    private final double segundosPorTick;
    private final List<Simulado> vehiculos;

    RouteSimulator(TelemetryService telemetry, @Value("${app.simulator.enabled:true}") boolean enabled,
            @Value("${app.simulator.tick-ms:2000}") long tickMs) {
        this.telemetry = telemetry;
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
                telemetry.ingest(DemoDataSeeder.claveDe(s.placa()), new TelemetryRequest(lectura.lat(),
                        lectura.lng(), lectura.speedKmh(), lectura.heading(), null));
            } catch (InvalidDeviceKeyException e) {
                // Todavía no existe el vehículo: el reloj puede arrancar antes que el seeder. Se reintenta en el próximo tick.
            }
        }
    }

    private record Simulado(String placa, SimulatedVehicle vehiculo) {
    }
}
