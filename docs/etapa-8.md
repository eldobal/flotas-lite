# Etapa 8: demo y simulador

Con el perfil `demo`, la app se llena sola: tres vehículos recorren Santiago, generan alertas y se ven en tiempo real. No hace falta un GPS para probar todo el sistema.

## Probarlo

Arranca con `./run.sh` (perfil `demo`). En otra terminal:

```bash
node tools/escuchar.mjs demo@flotas.dev TU_CLAVE_DEMO
```

Cada 2 segundos llegan posiciones de `SIM-001` (camión), `SIM-002` (furgón) y `SIM-003` (moto). Las alertas de velocidad aparecen seguido, porque los vehículos a veces superan su límite. La moto entra y sale del Parque O'Higgins, y el camión pasa por Providencia: esas alertas de geocerca tardan un par de minutos, porque hay que recorrer el trazado.

En Swagger, `GET /api/alerts` muestra lo mismo que llega por el WebSocket.

## Lo que hay que entender

**La demo usa el camino real.** [RouteSimulator](../src/main/java/cl/baldovinos/flotas/simulator/RouteSimulator.java) envía cada lectura por `TelemetryService.ingest`, igual que un GPS. Pasa por la clave, el historial, las geocercas, las alertas y el WebSocket. Si algo falla en producción, falla también aquí.

**El reloj y la lógica están separados.** [SimulatedVehicle](../src/main/java/cl/baldovinos/flotas/simulator/SimulatedVehicle.java) no sabe nada de Spring: calcula distancia, velocidad y rumbo. Por eso se prueba con un test unitario, sin base de datos. El reloj solo lo llama cada 2 segundos.

**Semilla fija en los tests.** Con `new Random(42)`, la velocidad simulada es siempre la misma en la prueba. Sin semilla, un test podría fallar a veces y no otras, y no sabrías por qué.

La clave del usuario demo no está en el código: sale de `DEMO_PASSWORD`. En cambio, los vehículos `SIM-00x` usan claves GPS fijas (`demo-sim-001`, etc.), para que el simulador pueda enviar sin esperar la clave real. Son públicas, y solo existen en el perfil `demo`. Una clave real se muestra una vez y nunca se guarda en claro.

**El seeder es idempotente.** [DemoDataSeeder](../src/main/java/cl/baldovinos/flotas/simulator/DemoDataSeeder.java) crea usuario, geocercas y vehículos solo si faltan. Reiniciar la app no duplica nada. La prueba `elSeederCreaLosDatosUnaSolaVezAunqueSeCorraDeNuevo` lo comprueba.

**Un atajo conocido.** Al terminar el trazado, el vehículo vuelve al inicio de un salto. Un vehículo real daría la vuelta. Para la demo basta.

## Para practicar

1. Cambia `tick-ms` en `application.yml` a `10000`. ¿Qué cambia en el mapa y en las alertas?
2. En `Routes`, mueve el punto de inicio del camión dentro de Providencia. ¿Qué alerta aparece al arrancar?
3. Pon `app.simulator.enabled: false` y reinicia. ¿Siguen llegando posiciones? ¿Qué pasa con los vehículos ya creados?

## Preguntas para comprobar lo aprendido

- ¿Por qué el simulador envía por `TelemetryService` y no guarda las posiciones directamente?
- ¿Por qué `SimulatedVehicle` no tiene anotaciones de Spring?
- ¿Por qué `DemoDataSeederIntegrationTest` borra sus datos al terminar?

## Lo que sigue

Dockerfile, CI y README: la app lista para correr en cualquier máquina y para que alguien la pruebe sin instalar nada.
