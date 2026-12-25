package cl.baldovinos.flotas.alerts;

import cl.baldovinos.flotas.auth.CurrentUser;
import cl.baldovinos.flotas.common.NotFoundException;
import cl.baldovinos.flotas.geofences.GeofenceService;
import cl.baldovinos.flotas.geofences.GeofenceTransitionEvent;
import cl.baldovinos.flotas.telemetry.OverspeedEvent;
import cl.baldovinos.flotas.vehicles.VehicleService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Convierte los eventos de la flota en alertas. Los @EventListener corren dentro de la transacción de la lectura:
 * se guardan la posición y su alerta, o ninguna de las dos.
 */
@Service
@Transactional
public class AlertService {

    private static final Locale CHILE = Locale.forLanguageTag("es-CL");
    private static final Duration PLAZO_ENTRE_EXCESOS = Duration.ofMinutes(5);

    private final AlertRepository alerts;
    private final VehicleService vehicles;
    private final GeofenceService geofences;
    private final ApplicationEventPublisher events;
    private final Duration sinSenalTras;

    AlertService(AlertRepository alerts, VehicleService vehicles, GeofenceService geofences,
            ApplicationEventPublisher events, @Value("${app.alerts.no-signal-after}") Duration sinSenalTras) {
        if (sinSenalTras.compareTo(Duration.ofMinutes(1)) < 0) {
            throw new IllegalStateException("app.alerts.no-signal-after debe ser de al menos 1 minuto (PT1M)");
        }
        this.alerts = alerts;
        this.vehicles = vehicles;
        this.geofences = geofences;
        this.events = events;
        this.sinSenalTras = sinSenalTras;
    }

    @EventListener
    public void onGeofenceTransition(GeofenceTransitionEvent e) {
        var geofence = geofences.get(e.geofenceId());
        var plate = vehicles.get(e.vehicleId()).plate();
        switch (e.type()) {
            case ENTER -> {
                if (geofence.alertOnEnter()) {
                    save(new Alert(Alert.Type.GEOFENCE_ENTER, e.vehicleId(), e.geofenceId(),
                            plate + " entró a " + geofence.name(), e.lat(), e.lng()));
                }
            }
            case EXIT -> {
                if (geofence.alertOnExit()) {
                    save(new Alert(Alert.Type.GEOFENCE_EXIT, e.vehicleId(), e.geofenceId(),
                            plate + " salió de " + geofence.name(), e.lat(), e.lng()));
                }
            }
        }
    }

    @EventListener
    public void onOverspeed(OverspeedEvent e) {
        // Un vehículo que oscila en torno a su límite cruza muchas veces: con un plazo, un solo aviso por tanda.
        if (alerts.existsByVehicleIdAndTypeAndCreatedAtAfter(e.vehicleId(), Alert.Type.OVERSPEED,
                Instant.now().minus(PLAZO_ENTRE_EXCESOS))) {
            return;
        }
        var message = String.format(CHILE, "%s va a %.1f km/h (límite %.1f)",
                vehicles.get(e.vehicleId()).plate(), e.speedKmh(), e.limitKmh());
        save(new Alert(Alert.Type.OVERSPEED, e.vehicleId(), null, message, e.lat(), e.lng()));
    }

    // La primera revisión espera el mismo plazo: al arrancar, ningún GPS ha tenido tiempo de reportar.
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "${app.alerts.no-signal-after}")
    void revisarSenal() {
        revisarSenal(Instant.now());
    }

    public void revisarSenal(Instant ahora) {
        for (var v : alerts.findSilentVehicles(ahora.minus(sinSenalTras))) {
            var minutos = Duration.between(v.getLastRecordedAt(), ahora).toMinutes();
            save(new Alert(Alert.Type.NO_SIGNAL, v.getId(), null,
                    v.getPlate() + " sin señal hace " + minutos + " min", v.getLastLat(), v.getLastLng()));
        }
    }

    @Transactional(readOnly = true)
    public List<AlertResponse> list(CurrentUser usuario, boolean onlyOpen, int limit) {
        var page = PageRequest.of(0, limit);
        if (!usuario.isAdmin()) {
            return usuario.vehicleId() == null ? List.of()
                    : alerts.findByVehicle(usuario.vehicleId(), onlyOpen, page).stream().map(AlertResponse::from).toList();
        }
        var found = onlyOpen
                ? alerts.findByAcknowledgedAtIsNullOrderByCreatedAtDescIdDesc(page)
                : alerts.findAllByOrderByCreatedAtDescIdDesc(page);
        return found.stream().map(AlertResponse::from).toList();
    }

    public AlertResponse acknowledge(long id) {
        var alert = alerts.findById(id).orElseThrow(() -> new NotFoundException("No existe la alerta " + id));
        alert.acknowledge(); // Hibernate guarda el cambio al cerrar la transacción.
        return AlertResponse.from(alert);
    }

    /** Los ids que no existen se ignoran. Las ya reconocidas conservan su hora. */
    public List<AlertResponse> acknowledgeAll(List<Long> ids) {
        return alerts.findAllById(ids).stream()
                .peek(Alert::acknowledge)
                .map(AlertResponse::from)
                .toList();
    }

    private void save(Alert alert) {
        events.publishEvent(new AlertCreatedEvent(AlertResponse.from(alerts.save(alert))));
    }
}
