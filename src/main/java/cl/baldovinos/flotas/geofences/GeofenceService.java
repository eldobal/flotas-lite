package cl.baldovinos.flotas.geofences;

import cl.baldovinos.flotas.common.InvalidAreaException;
import cl.baldovinos.flotas.common.NotFoundException;
import cl.baldovinos.flotas.geofences.GeofenceTransitionEvent.Type;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Las reglas de las geocercas: su mantenimiento y la detección de entradas y salidas. */
@Service
@Transactional
public class GeofenceService {

    private static final Logger log = LoggerFactory.getLogger(GeofenceService.class);

    // Algo más que el error habitual de un GPS.
    private static final double MARGEN_SALIDA_M = 30;

    private final GeofenceRepository geofences;
    private final ApplicationEventPublisher events;

    GeofenceService(GeofenceRepository geofences, ApplicationEventPublisher events) {
        this.geofences = geofences;
        this.events = events;
    }

    public Geofence create(GeofenceRequests.Create request) {
        validate(request.area());
        return get(geofences.insert(request));
    }

    @Transactional(readOnly = true)
    public List<Geofence> list() {
        return geofences.findAll();
    }

    @Transactional(readOnly = true)
    public Geofence get(long id) {
        return geofences.findById(id).orElseThrow(() -> notFound(id));
    }

    public Geofence update(long id, GeofenceRequests.Update request) {
        validate(request.area());
        if (!geofences.update(id, request)) {
            throw notFound(id);
        }
        if (!request.active()) {
            geofences.removeAllInside(id);
        }
        return get(id);
    }

    public void deactivate(long id) {
        if (!geofences.deactivate(id)) {
            throw notFound(id);
        }
        // Sin esto, la próxima lectura parecería una salida de la zona desactivada.
        geofences.removeAllInside(id);
    }

    /**
     * Compara las zonas de esta lectura con las de la anterior y publica un evento por cada cruce.
     * Debe llamarse con la fila del vehículo ya bloqueada, para que dos lecturas simultáneas no detecten el mismo cruce.
     */
    public void track(long vehicleId, double lat, double lng, Instant recordedAt) {
        var before = geofences.findInside(vehicleId);
        var now = new HashSet<>(geofences.findActiveContaining(lat, lng));
        if (!now.containsAll(before)) {
            // Quieto junto al borde, el ruido del GPS lo pone dentro y fuera: sale solo al alejarse.
            now.addAll(geofences.findInsideWithin(vehicleId, lat, lng, MARGEN_SALIDA_M));
        }
        var changes = GeofenceTransitions.between(before, now);
        for (var id : changes.entered()) {
            geofences.addInside(vehicleId, id);
            publish(new GeofenceTransitionEvent(Type.ENTER, vehicleId, id, lat, lng, recordedAt));
        }
        for (var id : changes.exited()) {
            geofences.removeInside(vehicleId, id);
            publish(new GeofenceTransitionEvent(Type.EXIT, vehicleId, id, lat, lng, recordedAt));
        }
    }

    private void publish(GeofenceTransitionEvent event) {
        log.info("Geocerca {}: {} del vehículo {}", event.geofenceId(), event.type(), event.vehicleId());
        events.publishEvent(event);
    }

    private void validate(GeoPolygon area) {
        GeoShapes.validate(area);
        if (!geofences.isValid(area)) {
            throw new InvalidAreaException("el polígono no es válido: sus lados se cruzan o no encierra un área");
        }
    }

    private static NotFoundException notFound(long id) {
        return new NotFoundException("No existe la geocerca " + id);
    }
}
