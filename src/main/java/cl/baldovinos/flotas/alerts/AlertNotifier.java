package cl.baldovinos.flotas.alerts;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Avisa solo cuando la alerta ya quedó guardada: si la transacción falla, no se envía nada. */
@Component
class AlertNotifier {

    private final NotificationPort notifications;

    AlertNotifier(NotificationPort notifications) {
        this.notifications = notifications;
    }

    // shortcut: se envía en el mismo hilo de la petición del GPS, pasarlo a @Async cuando el envío use la red.
    @TransactionalEventListener
    public void onAlertCreated(AlertCreatedEvent event) {
        notifications.send(event.alert());
    }
}
