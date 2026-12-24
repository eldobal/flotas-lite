# Etapa 6: alertas

Hasta ahora los cruces de geocerca solo aparecían en la consola. Ahora quedan guardados como **alertas**, junto con los excesos de velocidad. Se pueden listar y marcar como vistas.

## Probarlo

Reinicia la app con `./run.sh` (antes detén la anterior con `Ctrl+C`). Necesitas un vehículo con límite de 60 km/h y la geocerca de la etapa 5.

1. Envía una posición **dentro** de la geocerca y a **82 km/h**:

```bash
curl -i localhost:8080/api/telemetry -H 'Content-Type: application/json' -H 'X-Device-Key: PEGA_LA_CLAVE' -d '{"lat":-33.45,"lng":-70.65,"speedKmh":82,"heading":90}'
```

2. En Swagger, abre `GET /api/alerts`. Verás dos: `GEOFENCE_ENTER` y `OVERSPEED`.
3. Copia el `id` de una y usa `POST /api/alerts/{id}/acknowledge`. Con `GET /api/alerts?open=true` ya no aparece.

En la consola sale una línea `[notificación]` por cada alerta.

Si no aparece ninguna, revisa la lectura anterior de ese vehículo: si ya estaba dentro o ya iba sobre el límite, no hay cambio que avisar.

## Una alerta de punta a punta

1. **[TelemetryService](../src/main/java/cl/baldovinos/flotas/telemetry/TelemetryService.java)** guarda la lectura. Si hubo un cruce o un exceso, se publica un evento.
2. **[AlertService](../src/main/java/cl/baldovinos/flotas/alerts/AlertService.java)** escucha el evento, guarda la alerta y publica `AlertCreatedEvent`.
3. Se confirma la transacción (**commit**): posición y alerta quedan guardadas juntas.
4. **[AlertNotifier](../src/main/java/cl/baldovinos/flotas/alerts/AlertNotifier.java)** se entera recién ahora y envía la notificación.

## Lo que hay que entender

**Los eventos separan las piezas.** `TelemetryService` no sabe que existen las alertas: publica «este vehículo superó su límite» y sigue. Es parecido a un `Stream` en Dart: quien emite no conoce a quien escucha. Para agregar otra reacción se escribe otro oyente, sin tocar telemetría.

**Dos tipos de oyente.** Esta es la idea más importante de la etapa:

| Anotación | Cuándo corre | Para qué se usa aquí |
|---|---|---|
| `@EventListener` | En el momento, dentro de la transacción | Guardar la alerta: se guarda todo o nada |
| `@TransactionalEventListener` | Después del commit | Notificar: no se avisa de algo que no quedó guardado |

Una fila en la base se puede deshacer. Una notificación enviada al teléfono, no.

**Avisar solo del cambio.** Un camión a 82 km/h durante una hora envía cientos de lecturas, pero genera una sola alerta. Se compara la velocidad nueva con la anterior y se avisa al pasar de «bajo el límite» a «sobre el límite». Es la misma idea que con las geocercas.

**El bloqueo de la fila.** Si dos lecturas del mismo vehículo llegan a la vez, ambas podrían ver «antes iba lento» y crear dos alertas. `@Lock(PESSIMISTIC_WRITE)` en [VehicleRepository](../src/main/java/cl/baldovinos/flotas/vehicles/VehicleRepository.java) hace que la segunda espere a que termine la primera. Los demás vehículos no esperan.

**Puerto y adaptador.** [NotificationPort](../src/main/java/cl/baldovinos/flotas/alerts/NotificationPort.java) dice *qué* se envía y [LoggingNotificationAdapter](../src/main/java/cl/baldovinos/flotas/alerts/LoggingNotificationAdapter.java) decide *cómo*: hoy, en la consola. Es como una clase abstracta `NotificationRepository` en Flutter con una implementación falsa. En la [etapa 13](etapa-13.md) se sumó el correo como adaptador nuevo, sin cambiar `AlertService`.

**Reconocer es idempotente.** Repetir la petición da el mismo resultado y conserva la hora original. Así, si a la app se le corta la red, puede reintentar sin miedo.

## Para practicar

Deshaz cada cambio al terminar.

1. Edita la geocerca con `alertOnEnter: false`, sal y vuelve a entrar. ¿Qué alertas se crean?
2. En `TelemetryService`, quita `!wasOver &&` y corre `./mvnw verify`. ¿Qué test falla y por qué?
3. En `AlertNotifier`, cambia `@TransactionalEventListener` por `@EventListener` y corre los tests. ¿Qué garantía se perdió?

Para correr los tests, define antes las variables de la etapa 1 (`JAVA_HOME` y las dos de Docker).

## Preguntas para comprobar lo aprendido

- ¿Qué pasa con la posición si falla el guardado de la alerta?
- ¿Por qué la notificación no puede enviarse dentro de la transacción?
- ¿Por qué una lectura atrasada no genera alertas?

## Lo que sigue

Etapa 7, **tiempo real**: enviar cada posición y cada alerta por el WebSocket que ya protegimos en la etapa 3.
