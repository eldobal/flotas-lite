package cl.baldovinos.flotas.alerts;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Escribe la notificación en la consola. Un adaptador nuevo para el correo. */
@Component
class LoggingNotificationAdapter implements NotificationPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationAdapter.class);

    @Override
    public boolean limitado() {
        return false;
    }

    @Override
    public void send(AlertResponse alert) {
        log.info("[notificación] {} — {}", alert.type(), alert.message());
    }
}
