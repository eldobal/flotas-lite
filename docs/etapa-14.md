# Flotas Lite, etapa 14: métricas y salud

Los logs cuentan qué pasó una vez. Las métricas responden «¿cuántas?», «¿qué tan rápido?» y «¿desde cuándo?».

## Cómo se usa

Con la app corriendo, en un puerto aparte del de la API:

```bash
curl http://localhost:8081/actuator/health
curl http://localhost:8081/actuator/prometheus | grep flotas_
```

| Métrica | Qué cuenta |
|---|---|
| `flotas_lecturas_total{resultado}` | Lecturas `nueva` y `repetida` |
| `flotas_alertas_total{tipo}` | Alertas creadas, por tipo |
| `flotas_avisos_total{canal, resultado}` | Avisos `enviado`, `fallido`, `frenado` o `descartado` (cola llena) |
| `http_server_requests_seconds` | Cantidad y duración de cada petición, por ruta y estado |
| `executor_queued_tasks{name="avisos"}` | Avisos esperando su turno |
| `hikaricp_connections_*` | Uso de las conexiones a la base |

Las tres primeras son nuestras; el resto viene con Spring Boot. Cada una aparece cuando ocurre por primera vez.

## Ver el historial con Prometheus

Actuator solo muestra los valores de este momento. Prometheus los lee cada 5 segundos y los guarda 15 días:

```bash
docker compose --profile metrics up -d --build
```

Abre `http://localhost:9090`, pega una consulta y elige la pestaña **Graph**. En **Status > Target health**, la API debe figurar como `UP`. La configuración está en [prometheus.yml](../prometheus.yml). Lee la API de Docker, no la que arranca `./run.sh`.


```promql
# Lecturas nuevas por segundo
sum(rate(flotas_lecturas_total{resultado="nueva"}[1m]))

# El 95 % de las lecturas del GPS se responde en menos de este tiempo
histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{uri="/api/telemetry"}[5m])))
```

## Lo que hay que entender

**Puerto aparte.** La API es pública y las métricas no: muestran rutas, volumen y errores. En producción, el puerto 8081 no se publica en internet; solo lo lee Prometheus desde la red interna.

**Contar después del commit.** [FleetMetrics](../src/main/java/cl/baldovinos/flotas/metrics/FleetMetrics.java) escucha los mismos eventos que el tiempo real. Si un lote se revierte, no suma.

**Pocas etiquetas.** Etiquetar por patente crearía una serie por vehículo y llenaría la memoria de Prometheus. Para mirar un vehículo está la base de datos.

**El correo no decide la salud.** Actuator revisa también el SMTP. Aquí está apagado: si el correo cae, la API sigue sirviendo y el contenedor no debe figurar como enfermo. Los fallos se ven en `flotas_avisos_total{resultado="fallido"}`.

## Para practicar

1. Envía dos veces la misma lectura y mira `flotas_lecturas_total`.
2. Define `NOTIFY_EMAIL_TO` sin encender Mailpit. ¿Qué métrica cambia? ¿Y la salud?

## Preguntas para comprobar lo aprendido

- ¿Por qué se mide el percentil 95 y no el promedio?
- Con dos instancias de la app, ¿qué hay que hacer con los contadores?
