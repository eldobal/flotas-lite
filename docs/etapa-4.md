# Etapa 4: telemetría

Ahora el GPS de un vehículo puede enviar su posición. La API la identifica por su clave, guarda la lectura en el historial, actualiza la última posición y publica un evento. Es el primer flujo que llega desde fuera, sin una persona detrás.

> El GPS **no usa JWT**: se identifica con la clave que recibió al crearse el vehículo.

## Probarlo

Con la app corriendo (perfil `demo`, como en la etapa 3):

1. En Swagger, crea un vehículo con `POST /api/vehicles`. Copia su `deviceKey`: **se muestra una sola vez**.
2. Envía una posición simulando el GPS:

```bash
curl -i localhost:8080/api/telemetry -H 'Content-Type: application/json' -H 'X-Device-Key: PEGA_LA_CLAVE' -d '{"lat":-33.4372,"lng":-70.6506,"speedKmh":42.5,"heading":90}'
```

Responde **201** con el `id` de la lectura. Si omites `recordedAt`, el servidor usa su propia hora.

3. Revisa la última posición con `GET /api/vehicles/{id}` y el historial con `GET /api/vehicles/{id}/positions?limit=10`. Ambos piden el token de siempre.

## Una lectura de punta a punta

1. **[TelemetryController](src/main/java/cl/baldovinos/flotas/telemetry/TelemetryController.java)** recibe la clave en la cabecera `X-Device-Key` y valida el cuerpo con `@Valid`.
2. **[TelemetryService](src/main/java/cl/baldovinos/flotas/telemetry/TelemetryService.java)** hashea la clave con SHA-256 y busca el vehículo activo con ese hash. Si no lo encuentra, lanza `InvalidDeviceKeyException` y la API responde 401.
3. Guarda una fila nueva en `positions`. El historial nunca se edita, pero caduca: ver «El historial dura 30 días».
4. Actualiza la última posición con una sola sentencia SQL, en **[VehicleRepository](src/main/java/cl/baldovinos/flotas/vehicles/VehicleRepository.java)**: solo cambia si la lectura es más reciente que la guardada.
5. Publica `PositionRecordedEvent`. Nadie lo escucha todavía: las geocercas y alertas lo usarán en las etapas 5 y 6.

Todo ocurre en una transacción: si algo falla, no queda ni la lectura ni el evento.

## Lo que hay que entender

**Una lectura antigua no pisa la última posición.** Un GPS con mala señal puede enviar lecturas atrasadas. La actualización dice: «cámbiame solo si lo que llega es más nuevo». Esa comparación ocurre dentro de la base, en una sola sentencia, así que dos envíos simultáneos tampoco se pisan. Lo pruebas en `unaLecturaAntiguaNoPisaLaUltimaPosicion`.

**Un GPS con el reloj adelantado no debe bloquear el vehículo.** Si `recordedAt` queda más de cinco minutos en el futuro, la lectura se rechaza. De lo contrario, una hora mal puesta impediría actualizar la última posición durante horas.

**`@DynamicUpdate` en `Vehicle`.** Sin él, Hibernate reescribe todas las columnas al guardar un vehículo, incluida la última posición. Si se editaba el vehículo mientras llegaba un GPS, el cambio viejo podía ganar. Ahora solo se escriben las columnas modificadas.

**La clave nunca se compara en texto plano.** El servidor guarda solo su hash y lo busca por él, igual que en la etapa 2.

**El historial dura 30 días.** Cada noche a las 04:15 (hora del servidor), `borrarAntiguas` elimina para siempre las posiciones más antiguas que `app.positions.retention`. Sin ese límite, tres vehículos suman unas 130.000 filas al día. La última posición no se pierde, porque vive en `vehicles`. Con un plazo menor a un día la app no arranca: un `0` por error borraría todo.

**Los errores no revelan demasiado.** Clave inexistente y vehículo inactivo responden lo mismo. Así nadie puede descubrir qué vehículos existen probando claves.

## Para practicar

1. Envía tres lecturas con `recordedAt` en orden inverso y observa qué queda como última posición.
2. Desactiva el vehículo con `DELETE` y envía una lectura. ¿Qué código devuelve?
3. Quita `isActive` del filtro en `TelemetryService`, corre `./mvnw verify` y mira qué test falla.

## Preguntas para comprobar lo aprendido

- ¿Por qué la actualización de la última posición va en SQL y no en Java?
- ¿Qué pasaría con `@DynamicUpdate` quitado, si alguien edita el vehículo mientras llega un GPS?
- ¿Por qué el GPS no recibe un token JWT?

## Lo que sigue

Etapa 5, **geocercas**: polígonos en PostGIS y detección de entrada y salida de cada vehículo.
