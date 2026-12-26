# Etapa 7: tiempo real

Hasta ahora la app tenía que preguntar a la API cada pocos segundos. Ahora el servidor **avisa**: cada posición y cada alerta llegan por el WebSocket que protegimos en la etapa 3.

## Probarlo

Reinicia la app con `./run.sh` (antes detén la anterior con `Ctrl+C`). En otra terminal, escucha con tu usuario:

```bash
node tools/escuchar.mjs demo@flotas.dev TU_CLAVE_DEMO
```

Verás `conectado: escuchando...`. Ahora envía posiciones de un vehículo, como en las etapas 4 a 6. Cada una aparece en `/topic/fleet`, y las alertas en `/topic/alerts`.

Para ver el cierre por token, usa un token que venza pronto (la prueba automática lo hace). Cuando vence, el servidor cierra la conexión y el script muestra `conexión cerrada (1008) token vencido`.

## Una posición de punta a punta

1. **[TelemetryService](../src/main/java/cl/baldovinos/flotas/telemetry/TelemetryService.java)** guarda la lectura y publica `PositionRecordedEvent`, solo si es la más reciente.
2. Se confirma la transacción (**commit**).
3. **[LiveBroadcaster](../src/main/java/cl/baldovinos/flotas/live/LiveBroadcaster.java)** se entera recién ahora y envía el mensaje a `/topic/fleet`.

Las alertas siguen el mismo camino, con `AlertCreatedEvent` y `/topic/alerts`.

> **Desde la etapa 15**, esos dos temas son solo del administrador. Un conductor escucha `/topic/vehicles/{id}/positions` y `/topic/vehicles/{id}/alerts` de su vehículo; con cualquier otro tema, el servidor cierra la conexión.

## Lo que hay que entender

**Solo se transmite lo confirmado.** Igual que las notificaciones de la etapa 6, el envío va después del commit. Si la transacción falla, nadie recibe una posición que no quedó guardada. El test `unaPosicionRevertidaNoSeEnvia` lo comprueba.

**Lo atrasado no se transmite.** Una lectura antigua queda en el historial, pero no se envía: si lo hiciera, el vehículo saltaría hacia atrás en el mapa.

**Los clientes solo escuchan.** [StompAuthInterceptor](../src/main/java/cl/baldovinos/flotas/config/StompAuthInterceptor.java) rechaza cualquier `SEND` de un cliente. Sin esto, cualquiera con un token podría mostrar posiciones falsas a todos. El test `unClienteNoPuedeEnviarMensajesAlTema` lo comprueba.

**El token también vence en el WebSocket.** Un token vale una hora, pero una conexión abierta podría seguir mucho más. [LiveSessions](../src/main/java/cl/baldovinos/flotas/live/LiveSessions.java) guarda cuándo vence cada conexión y la cierra en cuanto llega esa hora, revisando cada segundo.

Lo guardamos en memoria, así que funciona con **una sola instancia**. Si la app corre en varias, cada una vería solo sus propias conexiones. Ahí habrá que compartir ese registro.

**Un oyente por tema, no por consulta.** En Flutter, la app se suscribe una vez y actualiza el estado cada vez que llega un mensaje. No vuelve a pedir la flota.

## En Flutter

Con el paquete `stomp_dart_client` (revisa la versión en `pubspec.yaml`):

```dart
final cliente = StompClient(
  config: StompConfig(
    url: 'ws://localhost:8080/ws',
    stompConnectHeaders: {'Authorization': 'Bearer $token'},
    onConnect: (frame) {
      cliente.subscribe(
        destination: '/topic/fleet',
        callback: (frame) => print(frame.body), // JSON con la posición
      );
    },
  ),
);
cliente.activate();
```

Cuando la conexión se cierra por token vencido, la app debe pedir un token nuevo con el login y volver a llamar a `activate()`.

## Para practicar

1. Envía una posición con `recordedAt` del pasado y revisa que no llegue a `/topic/fleet`. Después, mira el historial: sí quedó guardada.
2. Quita `@TransactionalEventListener` de `LiveBroadcaster` y corre `./mvnw verify`. ¿Qué test falla y por qué?
3. Cambia `fixedDelay = 1000` por `60000` en `LiveSessions`. ¿Cuánto tarda en cerrarse una conexión vencida ahora?

## Preguntas para comprobar lo aprendido

- ¿Por qué la difusión va después del commit y no dentro de la transacción?
- ¿Por qué un cliente no puede enviar mensajes al tema, aunque esté autenticado?
- ¿Qué pasaría con `LiveSessions` si la app corriera en dos instancias?

## Lo que sigue

Etapa 8, **demo y simulador**: vehículos virtuales que recorren Santiago en el perfil `demo`, para ver la app funcionando sin un GPS real.
