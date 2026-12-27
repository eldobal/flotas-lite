package cl.baldovinos.flotas.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import cl.baldovinos.flotas.alerts.Alert;
import cl.baldovinos.flotas.alerts.AlertResponse;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class NotificationAdaptersTest {

    private static final AlertResponse ALERTA = new AlertResponse(7L, Alert.Type.OVERSPEED, 3, null,
            "AB-1234 va a 90 km/h", -33.4, -70.6, Instant.parse("2026-12-24T10:00:00Z"), Instant.parse("2026-12-24T14:00:00Z"), null);

    @Test
    void elCorreoLlevaElMensajeYElMapa() {
        var smtp = mock(JavaMailSender.class);

        new EmailNotificationAdapter(smtp, new String[] {"jefe@ejemplo.test"}, "flotas@ejemplo.test").send(ALERTA);

        var enviado = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp).send(enviado.capture());
        assertThat(enviado.getValue().getTo()).containsExactly("jefe@ejemplo.test");
        assertThat(enviado.getValue().getSubject()).contains("AB-1234");
        assertThat(enviado.getValue().getText()).contains("mlat=-33.4").contains("Hora: 2026-12-24T10:00:00Z");
    }

}
