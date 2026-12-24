# Flotas Lite, etapa 12: alerta «sin señal»

Las otras alertas nacen de una lectura. Esta nace de su **falta**: un GPS apagado, roto o sin cobertura.

## Cómo funciona

Cada minuto, [AlertService](../src/main/java/cl/baldovinos/flotas/alerts/AlertService.java) busca vehículos activos cuya última lectura tenga más de `app.alerts.no-signal-after` (5 minutos) y crea una alerta `NO_SIGNAL` con su última posición. Sale por `/topic/alerts` como las demás.

- Una sola alerta por silencio. Cuando el vehículo vuelve a enviar y calla otra vez, hay una nueva.
- Un vehículo que nunca envió nada no alerta.
- Se mira la hora del GPS (`recordedAt`), no la de llegada. Un GPS que descarga su atraso en varios lotes puede dar una alerta falsa.
- La primera revisión ocurre 5 minutos después de arrancar, para no alertar a toda la flota al encender el servidor.

## Lo que hay que entender

**Un hecho que no ocurre no dispara eventos.** Por eso hace falta una tarea programada, no un `@EventListener`.

**La condición «ya avisé» sale de los datos:** existe una alerta posterior a la última lectura. No hay un campo extra ni memoria que se pierda al reiniciar.

**Restricciones en la base.** La migración `V4` amplía el `CHECK` de tipos. Las migraciones anteriores no se editan.

## Para practicar

1. Crea un vehículo, envía una posición con `recordedAt` de hace una hora y espera la alerta.
2. Desactiva el vehículo y comprueba que no alerta.

## Preguntas para comprobar lo aprendido

- ¿Qué pasaría con dos instancias de la app ejecutando la misma tarea?
- ¿Por qué no se guarda un campo `avisado` en `vehicles`?
