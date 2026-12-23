# Etapa 5: geocercas

Una **geocerca** es una zona dibujada en el mapa: una bodega, un parque, un cliente. Ahora la API guarda esas zonas y detecta cuándo un vehículo entra o sale de ellas.

> Todavía no se crean alertas. Se publica un evento por cada cruce y la etapa 6 lo escuchará.

## Probarlo

Reinicia la app para cargar el código nuevo (`Ctrl+C` y el comando de siempre). Luego, en Swagger:

1. Crea una geocerca con `POST /api/geofences`:

```json
{
  "name": "Centro de Santiago",
  "area": {
    "type": "Polygon",
    "coordinates": [[[-70.7,-33.5],[-70.6,-33.5],[-70.6,-33.4],[-70.7,-33.4],[-70.7,-33.5]]]
  }
}
```

2. Envía una posición **dentro**, con la clave de un vehículo tuyo:

```bash
curl -i localhost:8080/api/telemetry -H 'Content-Type: application/json' -H 'X-Device-Key: PEGA_LA_CLAVE' -d '{"lat":-33.45,"lng":-70.65,"speedKmh":30,"heading":90}'
```

3. Envía otra **fuera**: el mismo comando con `"lat":-33.60`.

En la consola de la app aparecen dos líneas: `Geocerca 1: ENTER del vehículo 1` y `Geocerca 1: EXIT del vehículo 1` (tus números pueden ser otros).

## El formato del polígono

Es **GeoJSON**, un estándar que entienden casi todos los mapas. Tres reglas:

- **Primero la longitud, después la latitud.** Al revés que `LatLng(lat, lng)` de Google Maps en Flutter. Es el error más común.
- **El último punto repite el primero**, para cerrar la figura. Un cuadrado lleva 5 puntos.
- Hay un nivel extra de corchetes porque un polígono puede tener agujeros: el primer anillo es el borde y los demás, los huecos.

## Una lectura de punta a punta

1. **[TelemetryService](../src/main/java/cl/baldovinos/flotas/telemetry/TelemetryService.java)** guarda la lectura, como en la etapa 4. Si es la más reciente, llama a `GeofenceService.track`.
2. **[GeofenceRepository](../src/main/java/cl/baldovinos/flotas/geofences/GeofenceRepository.java)** pregunta a la base dos cosas: en qué zonas estaba el vehículo (tabla `vehicle_inside_geofences`) y en cuáles está ahora (`ST_Contains`).
3. **[GeofenceTransitions](../src/main/java/cl/baldovinos/flotas/geofences/GeofenceTransitions.java)** compara las dos listas.
4. **[GeofenceService](../src/main/java/cl/baldovinos/flotas/geofences/GeofenceService.java)** actualiza la tabla y publica un `GeofenceTransitionEvent` por cada cruce.

Todo va en la misma transacción que la posición: se guarda todo o nada.

## Lo que hay que entender

**Entrar es un cambio, no un estado.** Un camión estacionado en la bodega envía «estoy dentro» cada pocos segundos, pero entró una sola vez. Por eso se guarda dónde estaba antes. Es como `listenWhen` de un `BlocListener`: reaccionas cuando el estado cambia, no cada vez que llega.

| Antes | Ahora | Resultado |
|---|---|---|
| fuera | dentro | `ENTER` |
| dentro | dentro | nada |
| dentro | fuera | `EXIT` |

**La base hace la geometría.** `ST_Contains(area, punto)` responde si el punto está dentro. El índice GIST descarta primero las zonas lejanas, así que no se revisan una por una. Un punto justo sobre el borde cuenta como fuera.

**SQL a mano en vez de JPA.** En vehículos usamos una `@Entity` y Spring escribía el SQL. Aquí usamos `JdbcClient`, porque JPA no conoce los polígonos sin otra librería. En Flutter sería como pasar de `drift` a `sqflite`: más texto, pero ves exactamente qué se ejecuta. Los valores van siempre como parámetros (`:id`), nunca pegados al texto, para evitar inyección SQL.

**Dos niveles de validación.** [GeoShapes](../src/main/java/cl/baldovinos/flotas/geofences/GeoShapes.java) revisa lo simple: anillo cerrado, 4 puntos o más, coordenadas en rango. PostGIS revisa lo difícil con `ST_IsValid`, por ejemplo una figura con forma de moño cuyos lados se cruzan.

**Las lecturas atrasadas no cuentan.** Dicen dónde estaba el vehículo, no dónde está. Se guardan en el historial, pero no generan cruces.

**Dos lecturas a la vez no duplican el evento.** Actualizar la última posición bloquea la fila del vehículo hasta el final de la transacción, así que la segunda lectura espera su turno y ve lo que dejó la primera.

**Desactivar una zona no es salir de ella.** `DELETE` pone `active = false` y olvida quién estaba dentro. Si no, la siguiente lectura parecería una salida.

## Para practicar

1. Intercambia latitud y longitud en el polígono de ejemplo. La API lo acepta: ¿por qué? ¿En qué parte del mundo queda?
2. Crea dos geocercas que se superpongan y envía un punto en la zona común. ¿Cuántos `ENTER` aparecen?
3. En `TelemetryService`, quita el `if (updated > 0)` y deja solo la llamada. Corre `./mvnw verify` y mira qué test falla. Después deshaz el cambio.

## Preguntas para comprobar lo aprendido

- ¿Para qué sirve `vehicle_inside_geofences` si ya tenemos el historial de posiciones?
- ¿Por qué `GeofenceTransitionsTest` no necesita base de datos y los demás sí?
- ¿Qué pasaría con el evento si la transacción falla después de publicarlo?

## Lo que sigue

Etapa 6, **alertas**: escuchar estos cruces y los excesos de velocidad, guardarlos y poder marcarlos como vistos.
