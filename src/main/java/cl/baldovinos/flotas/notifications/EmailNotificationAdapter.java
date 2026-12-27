package cl.baldovinos.flotas.notifications;

import cl.baldovinos.flotas.alerts.AlertResponse;
import cl.baldovinos.flotas.alerts.NotificationPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Solo existe si hay destinatarios. Necesita además un servidor SMTP (SPRING_MAIL_HOST). */
@Component
@ConditionalOnExpression("!'${app.notifications.email.to:}'.isBlank()")
class EmailNotificationAdapter implements NotificationPort {

    private final JavaMailSender mail;
    private final String[] para;
    private final String de;

    EmailNotificationAdapter(JavaMailSender mail, @Value("${app.notifications.email.to}") String[] para,
            @Value("${app.notifications.email.from}") String de) {
        this.mail = mail;
        this.para = para;
        this.de = de;
    }

    @Override
    public void send(AlertResponse alert) {
        var mensaje = new SimpleMailMessage();
        mensaje.setFrom(de);
        mensaje.setTo(para);
        mensaje.setSubject("Flotas Lite: " + alert.message());
        mensaje.setText("""
                %s
                Hora: %s
                Mapa: https://www.openstreetmap.org/?mlat=%s&mlon=%s#map=16/%s/%s
                """.formatted(alert.message(), alert.occurredAt(), alert.lat(), alert.lng(), alert.lat(), alert.lng()));
        mail.send(mensaje);
    }
}
