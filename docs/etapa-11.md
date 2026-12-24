# Flotas Lite, etapa 11: viajes, paradas y distancia

El historial son puntos sueltos. Aquí se convierten en algo útil: cuánto anduvo el vehículo, en qué viajes y dónde paró.

## Cómo se usa

`GET /api/vehicles/{id}/trips?from=...&to=...` devuelve `distanceKm`, `trips` y `stops`. Sin fechas, las últimas 24 horas. El rango máximo es de 7 días, y solo hay datos de los últimos 30 (la retención).

## Las reglas

- **Detenido:** menos de 3 km/h.
- **Parada:** detenido 10 minutos o más. Separa dos viajes.
- **Silencio:** más de 10 minutos sin lecturas también corta el viaje, y el salto no suma distancia.
- **Ruido:** entre dos lecturas detenidas no se suma distancia, porque el GPS «tiembla».

## Lo que hay que entender

**Se calcula al pedirlo.** No hay tabla de viajes: no puede quedar desactualizada, pero cada consulta lee el rango completo. Con muchos vehículos convendría guardar los viajes cerrados.

**La lógica está separada de la base.** [Trips](../src/main/java/cl/baldovinos/flotas/telemetry/Trips.java) recibe una lista y devuelve un resumen, así que sus pruebas no necesitan base ni Spring.

**Haversine** mide la distancia sobre la curvatura de la Tierra entre dos coordenadas. Se suman los tramos en línea recta, por lo que en curvas queda algo corta.

## Para practicar

1. Cambia `PARADA` a 1 minuto y mira qué pruebas fallan.
2. Pide los viajes de un vehículo del demo. ¿Tiene paradas? ¿Por qué?

## Preguntas para comprobar lo aprendido

- ¿Qué pasa con la distancia si el GPS envía cada 5 minutos en vez de cada 2 segundos?
- ¿Cuándo convendría guardar los viajes en una tabla?
