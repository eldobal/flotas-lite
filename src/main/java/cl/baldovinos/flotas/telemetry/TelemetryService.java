package cl.baldovinos.flotas.telemetry;

import cl.baldovinos.flotas.common.InvalidDeviceKeyException;
import cl.baldovinos.flotas.common.NotFoundException;
import cl.baldovinos.flotas.geofences.GeofenceService;
import cl.baldovinos.flotas.telemetry.TelemetryResponses.PositionView;
import cl.baldovinos.flotas.common.RandomKeys;
import cl.baldovinos.flotas.vehicles.VehicleRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recibe lecturas del GPS: identifica el vehículo, guarda el historial, actualiza la última posición
 * y revisa las geocercas y la velocidad.
 */
@Service
@Transactional
public class TelemetryService {

    private static final Logger log = LoggerFactory.getLogger(TelemetryService.class);

    private final VehicleRepository vehicles;
    private final PositionRepository positions;
    private final GeofenceService geofences;
    private final ApplicationEventPublisher events;
    private final Duration retencion;

    TelemetryService(VehicleRepository vehicles, PositionRepository positions, GeofenceService geofences,
            ApplicationEventPublisher events, @Value("${app.positions.retention}") Duration retencion) {
        // Un cero o un negativo por error borraría todo el historial.
        if (retencion.compareTo(Duration.ofDays(1)) < 0) {
            throw new IllegalStateException("app.positions.retention debe ser de al menos 1 día (P1D)");
        }
        this.vehicles = vehicles;
        this.positions = positions;
        this.geofences = geofences;
        this.events = events;
        this.retencion = retencion;
    }

    public long ingest(String deviceKey, TelemetryRequest request) {
        if (deviceKey == null || deviceKey.isBlank()) {
            throw new InvalidDeviceKeyException();
        }
        var vehicle = vehicles.findByDeviceKeyHash(RandomKeys.hash(deviceKey.strip()))
                .filter(v -> v.isActive())
                .orElseThrow(InvalidDeviceKeyException::new);

        var at = request.recordedAt() != null ? request.recordedAt() : Instant.now();
        var saved = positions.save(new Position(vehicle.getId(), request.lat(), request.lng(),
                request.speedKmh(), request.heading(), at));
        var updated = vehicles.updateLastPosition(vehicle.getId(), request.lat(), request.lng(),
                request.speedKmh(), request.heading(), at);

        // Una lectura atrasada no dice dónde está el vehículo ahora: no se transmite ni genera cruces ni excesos.
        if (updated > 0) {
            events.publishEvent(new PositionRecordedEvent(vehicle.getId(), vehicle.getPlate(), request.lat(),
                    request.lng(), request.speedKmh(), request.heading(), at));
            geofences.track(vehicle.getId(), request.lat(), request.lng(), at);
            var limit = vehicle.getSpeedLimitKmh();
            // vehicle se leyó antes de actualizar: aún tiene la velocidad anterior (null en la primera lectura).
            var wasOver = vehicle.getLastSpeedKmh() != null && vehicle.getLastSpeedKmh() > limit;
            if (!wasOver && request.speedKmh() > limit) {
                events.publishEvent(new OverspeedEvent(vehicle.getId(), request.speedKmh(), limit,
                        request.lat(), request.lng()));
            }
        }
        return saved.getId();
    }

    // Cada noche, borra las posiciones vencidas. La última posición vive en vehicles y no se toca.
    // shortcut: un solo DELETE que recorre la tabla; con millones de filas por noche, particionar por mes.
    @Scheduled(cron = "0 15 4 * * *")
    public void borrarAntiguas() {
        log.info("Retención: {} posiciones borradas", positions.deleteOlderThan(Instant.now().minus(retencion)));
    }

    @Transactional(readOnly = true)
    public List<PositionView> history(long vehicleId, int limit) {
        if (!vehicles.existsById(vehicleId)) {
            throw new NotFoundException("No existe el vehículo " + vehicleId);
        }
        return positions.findByVehicleIdOrderByRecordedAtDesc(vehicleId, PageRequest.of(0, limit))
                .stream().map(PositionView::from).toList();
    }
}
