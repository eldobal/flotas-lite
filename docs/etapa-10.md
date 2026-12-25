# Flotas Lite, etapa 10: lecturas por lote

Un GPS que pierde la señal acumula lecturas. Con `POST /api/telemetry/batch` las envía todas juntas.

## Cómo se usa

Misma cabecera `X-Device-Key` y cuerpo `{"readings": [ ... ]}`, con 1 a 200 lecturas. Cada una es igual a la de `/api/telemetry`, pero `recordedAt` es obligatorio. Responde 201 con `{"saved": n}`, donde `n` son las lecturas nuevas.

## Lo que hay que entender

**Todo o nada.** El lote es una transacción: si una lectura es inválida o algo falla, no queda ninguna. El GPS puede reintentar el lote completo sin adivinar qué entró.

**El orden importa.** Se procesan de la más antigua a la más nueva y cada una pasa por el mismo `ingest` de siempre. Así las entradas y salidas de geocercas ocurren en el orden real.

**Reintentar es seguro.** Si el lote se guardó pero la respuesta se perdió, el GPS lo reenvía y no se duplica nada: responde 201 con `saved: 0`. Una lectura es la misma si coinciden el vehículo y `recordedAt`; vale la primera que llegó, aunque la segunda traiga otros datos. Una lectura sin `recordedAt` usa la hora del servidor, así que su reintento cuenta como otra.

**Dos defensas.** `ingest` busca la lectura antes de guardarla, con la fila del vehículo bloqueada, para que dos envíos simultáneos pasen de a uno. La restricción única de [V7](../src/main/resources/db/migration/V7__posiciones_sin_duplicados.sql) lo garantiza en la base, aunque alguien escriba por otro camino.

**Las alertas llevan la hora de llegada,** no la de la lectura.

## Para practicar

1. Envía un lote en orden inverso y revisa la última posición.
2. Pon una latitud 95 en la tercera lectura. ¿Cuántas quedaron guardadas?

## Preguntas para comprobar lo aprendido

- ¿Por qué `recordedAt` es opcional de a una, pero obligatorio en lote?
- ¿Por qué hace falta la restricción única si `ingest` ya revisa antes de guardar?
