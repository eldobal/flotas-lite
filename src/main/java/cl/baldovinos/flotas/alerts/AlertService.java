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
                            plate + " entró a " + geofence.name(), e.lat(), e.lng(), e.recordedAt()));
                }
            }
            case EXIT -> {
                if (geofence.alertOnExit()) {
                    save(new Alert(Alert.Type.GEOFENCE_EXIT, e.vehicleId(), e.geofenceId(),
                            plate + " salió de " + geofence.name(), e.lat(), e.lng(), e.recordedAt()));
                }
            }
        }
    }

    @EventListener
    public void onOverspeed(OverspeedEvent e) {
        // Llega uno por cada lectura con exceso: con un plazo, un aviso cada 5 minutos mientras siga.
        // El plazo usa la hora del GPS: un lote atrasado trae excesos de horas distintas.
        if (alerts.existsByVehicleIdAndTypeAndOccurredAtAfter(e.vehicleId(), Alert.Type.OVERSPEED,
                e.recordedAt().minus(PLAZO_ENTRE_EXCESOS))) {
            return;
        }
        var message = String.format(CHILE, "%s va a %.1f km/h (límite %.1f)",
                vehicles.get(e.vehicleId()).plate(), e.speedKmh(), e.limitKmh());
        save(new Alert(Alert.Type.OVERSPEED, e.vehicleId(), null, message, e.lat(), e.lng(), e.recordedAt()));
    }

    // La primera revisión espera el mismo plazo: al arrancar, ningún GPS ha tenido tiempo de reportar.
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "${app.alerts.no-signal-after}")
    void revisarSenal() {
        revisarSenal(Instant.now());
    }

    public void revisarSenal(Instant ahora) {
        for (var v : alerts.findSilentVehicles(ahora.minus(sinSenalTras))) {
            var desde = v.getReactivatedAt() != null && v.getReactivatedAt().isAfter(v.getLastRecordedAt())
                    ? v.getReactivatedAt() : v.getLastRecordedAt();
            var minutos = Duration.between(desde, ahora).toMinutes();
            save(new Alert(Alert.Type.NO_SIGNAL, v.getId(), null,
                    v.getPlate() + " sin señal hace " + minutos + " min", v.getLastLat(), v.getLastLng(), ahora));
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
        return reconocer(alert);
    }

    /** Los ids que no existen se ignoran. Las ya reconocidas conservan su hora. */
    public List<AlertResponse> acknowledgeAll(List<Long> ids) {
        return alerts.findAllById(ids).stream()
                .map(this::reconocer)
                .toList();
    }

    private AlertResponse reconocer(Alert alert) {
        boolean cambio = alert.acknowledge(); // Hibernate guarda el cambio al cerrar la transacción.
        var respuesta = AlertResponse.from(alert);
        if (cambio) {
            events.publishEvent(new AlertAcknowledgedEvent(respuesta));
        }
        return respuesta;
    }

    private void save(Alert alert) {
        events.publishEvent(new AlertCreatedEvent(AlertResponse.from(alerts.save(alert))));
    }
}
