package cl.baldovinos.flotas.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;

class AsyncConfigTest {

    @Test
    void conLaColaLlenaElAvisoSeDescartaYSeCuenta() {
        var registry = new SimpleMeterRegistry();
        var executor = new AsyncConfig().avisos(registry);
        executor.initialize();
        var liberar = new CountDownLatch(1);
        try {
            // 2 hilos ocupados y 100 avisos en cola: el siguiente ya no cabe.
            for (int i = 0; i < 103; i++) {
                executor.execute(() -> esperar(liberar));
            }
            assertThat(registry.get("flotas.avisos").tag("resultado", "descartado").counter().count()).isEqualTo(1);
        } finally {
            liberar.countDown();
            executor.shutdown();
        }
    }

    private static void esperar(CountDownLatch liberar) {
        try {
            liberar.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
