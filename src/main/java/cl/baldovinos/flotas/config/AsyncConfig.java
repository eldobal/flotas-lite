package cl.baldovinos.flotas.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Los avisos salen en hilos aparte: un SMTP lento no debe frenar la petición del GPS. */
@Configuration
@EnableAsync
class AsyncConfig {

    // shortcut: la cola vive en memoria y los avisos pendientes se pierden al reiniciar; tabla outbox si importa.
    @Bean("avisos")
    ThreadPoolTaskExecutor avisos(MeterRegistry registry) {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("avisos-");
        executor.setRejectedExecutionHandler((tarea, pool) -> {
            registry.counter("flotas.avisos", "canal", "todos", "resultado", "descartado").increment();
            LoggerFactory.getLogger(AsyncConfig.class).warn("Cola de avisos llena: se descarta un aviso");
        });
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}
