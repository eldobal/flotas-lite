package cl.baldovinos.flotas.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.IntegrationTest;
import cl.baldovinos.flotas.telemetry.ReadingReceivedEvent;
import io.micrometer.core.instrument.MeterRegistry;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

class MetricsIntegrationTest extends IntegrationTest {

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    MeterRegistry registry;

    @Value("${local.management.port}")
    int puerto;

    @Test
    void soloCuentaLoQueSeConfirma() {
        var aparte = new TransactionTemplate(transactions);
        aparte.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        double antes = nuevas();

        aparte.executeWithoutResult(tx -> {
            events.publishEvent(new ReadingReceivedEvent(true));
            tx.setRollbackOnly();
        });
        assertThat(nuevas()).isEqualTo(antes);

        aparte.executeWithoutResult(tx -> events.publishEvent(new ReadingReceivedEvent(true)));
        assertThat(nuevas()).isEqualTo(antes + 1);
    }

    @Test
    void laSaludYLasMetricasSoloEstanEnSuPuerto() throws Exception {
        registry.counter("flotas.lecturas", "resultado", "nueva").increment();

        assertThat(pedir("/actuator/health").body()).contains("UP").doesNotContain("components");
        assertThat(pedir("/actuator/prometheus").body()).contains("flotas_lecturas_total{resultado=\"nueva\"}");
        assertThat(pedir("/actuator/env").statusCode()).isEqualTo(404);

        // En el puerto de la API no existen.
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isNotFound());
    }

    private double nuevas() {
        return registry.counter("flotas.lecturas", "resultado", "nueva").count();
    }

    private HttpResponse<String> pedir(String ruta) throws Exception {
        try (var http = HttpClient.newHttpClient()) {
            return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }
}
