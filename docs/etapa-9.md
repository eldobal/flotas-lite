# Flotas Lite, etapa 9: historial por fechas y paginado

Antes solo se veían las últimas 500 lecturas. Ahora puedes pedir un rango de fechas y recorrerlo por páginas.

## Cómo se usa

`GET /api/vehicles/{id}/positions`, con todo opcional:

| Parámetro | Para qué |
|---|---|
| `from`, `to` | Rango de `recordedAt`, en ISO-8601 (`2026-12-24T00:00:00Z`), ambos incluidos |
| `limit` | Tamaño de página, de 1 a 500 (100 por defecto) |
| `before`, `beforeId` | `recordedAt` e `id` del último elemento de la página anterior |

La respuesta sigue siendo una lista. Cuando llega vacía, no hay más.

## Lo que hay que entender

**Paginar por cursor y no por número de página.** Con `page=3`, la base lee y descarta las páginas 1 y 2. Además, como llegan lecturas todo el tiempo, los elementos se correrían y verías repetidos. El cursor dice «dame lo anterior a esto»: es rápido gracias al índice `(vehicle_id, recorded_at DESC)` y no se corre.

**Por qué el cursor lleva el `id`.** Cuando se escribió, dos lecturas de un vehículo podían tener la misma hora, y con solo `before` una se perdería. Desde la migración V7 la hora es única por vehículo; el `id` se mantiene para no cambiar la API.

Lo ves en [PositionRepository](../src/main/java/cl/baldovinos/flotas/telemetry/PositionRepository.java).

## Para practicar

1. Pide `limit=2` tres veces, pasando el cursor, y comprueba que no se repite ningún `id`.
2. Envía `from` posterior a `to`. ¿Qué código devuelve?

## Preguntas para comprobar lo aprendido

- ¿Qué pasaría con `page=3` si entran diez lecturas entre una petición y otra?
- ¿Por qué el índice empieza por `vehicle_id`?
