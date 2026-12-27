package cl.baldovinos.flotas.telemetry;

import cl.baldovinos.flotas.common.InvalidDeviceKeyException;
import cl.baldovinos.flotas.common.InvalidFieldException;
import cl.baldovinos.flotas.common.NotFoundException;
import cl.baldovinos.flotas.geofences.GeofenceService;
import cl.baldovinos.flotas.telemetry.TelemetryResponses.PositionView;
import cl.baldovinos.flotas.common.RandomKeys;
import cl.baldovinos.flotas.vehicles.VehicleRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Recibe lecturas del GPS: identifica el vehículo, guarda el historial, actualiza la última posición
 * y revisa las geocercas y la velocidad.
 */
@Service
@Transactional
public class TelemetryService {

    private static final Logger log = LoggerFactory.getLogger(TelemetryService.class);

    private static final Instant SIN_LIMITE = Instant.parse("9999-01-01T00:00:00Z");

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

    /** nueva es false si esa lectura ya estaba guardada: el id es el de la original. */
    public record Ingesta(long id, boolean nueva) {
    }

    /** Una lectura es la misma si coinciden el vehículo y la hora. Repetirla no guarda ni avisa nada. */
    public Ingesta ingest(String deviceKey, TelemetryRequest request) {
        if (deviceKey == null || deviceKey.isBlank()) {
            throw new InvalidDeviceKeyException();
        }
        var vehicle = vehicles.findByDeviceKeyHash(RandomKeys.hash(deviceKey.strip()))
                .filter(v -> v.isActive())
                .orElseThrow(InvalidDeviceKeyException::new);

        var at = request.recordedAt() != null ? request.recordedAt() : Instant.now();
        // La fila del vehículo está bloqueada: otro envío de la misma lectura espera y la encuentra aquí.
        var repetida = positions.findByVehicleIdAndRecordedAt(vehicle.getId(), at);
        if (repetida.isPresent()) {
            events.publishEvent(new ReadingReceivedEvent(false));
            return new Ingesta(repetida.get().getId(), false);
        }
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
            if (request.speedKmh() > limit) {
                events.publishEvent(new OverspeedEvent(vehicle.getId(), request.speedKmh(), limit,
                        request.lat(), request.lng(), at));
            }
        }
        events.publishEvent(new ReadingReceivedEvent(true));
        return new Ingesta(saved.getId(), true);
    }

    /** Todo o nada. De la más antigua a la más nueva, para que geocercas y excesos ocurran en orden. Devuelve cuántas eran nuevas. */
    public int ingestBatch(String deviceKey, List<TelemetryRequest> readings) {
        if (readings.stream().anyMatch(r -> r.recordedAt() == null)) {
            throw new InvalidFieldException("readings", "cada lectura debe traer recordedAt");
        }
        int nuevas = 0;
        for (var r : readings.stream().sorted(Comparator.comparing(TelemetryRequest::recordedAt)).toList()) {
            if (ingest(deviceKey, r).nueva()) {
                nuevas++;
            }
        }
        return nuevas;
    }

    // Cada noche, borra las posiciones vencidas. La última posición vive en vehicles y no se toca.
    // shortcut: un solo DELETE que recorre la tabla; con millones de filas por noche, particionar por mes.
    @Scheduled(cron = "0 15 4 * * *")
    public void borrarAntiguas() {
        log.info("Retención: {} posiciones borradas", positions.deleteOlderThan(Instant.now().minus(retencion)));
    }

    /** Viajes y paradas del rango; por defecto, las últimas 24 horas. */
    @Transactional(readOnly = true)
    public Trips.Summary trips(long vehicleId, Instant from, Instant to) {
        var hasta = to != null ? to : Instant.now();
        var desde = from != null ? from : hasta.minus(Duration.ofDays(1));
        if (desde.isAfter(hasta) || Duration.between(desde, hasta).compareTo(Duration.ofDays(7)) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El rango debe ser de 0 a 7 días");
        }
        if (!vehicles.existsById(vehicleId)) {
            throw new NotFoundException("No existe el vehículo " + vehicleId);
        }
        return Trips.of(positions.findByVehicleIdAndRecordedAtBetweenOrderByRecordedAtAsc(vehicleId, desde, hasta));
    }

    /** Del más nuevo al más antiguo. from, to y el cursor (before, beforeId) son opcionales. */
    @Transactional(readOnly = true)
    public List<PositionView> history(long vehicleId, Instant from, Instant to, Instant before, Long beforeId,
            int limit) {
        if ((before == null) != (beforeId == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "before y beforeId se envían juntos");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from no puede ser posterior a to");
        }
        if (!vehicles.existsById(vehicleId)) {
            throw new NotFoundException("No existe el vehículo " + vehicleId);
        }
        return positions.history(vehicleId, from != null ? from : Instant.EPOCH, to != null ? to : SIN_LIMITE,
                        before != null ? before : SIN_LIMITE, beforeId != null ? beforeId : Long.MAX_VALUE,
                        PageRequest.of(0, limit))
                .stream().map(PositionView::from).toList();
    }
}
