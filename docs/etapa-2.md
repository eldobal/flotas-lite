# Etapa 2: vehículos

Ya puedes crear, listar, editar y desactivar vehículos. Este es el primer módulo con las tres capas que repetiremos en los demás.

> Estos endpoints **no piden autenticación** hasta la etapa 3. No publiques la app todavía.

## Probarlo

Prepara la terminal como en la [etapa 1](etapa-1.md), levanta la base y corre la app:

```bash
docker compose up -d --wait db
```

```bash
./mvnw spring-boot:run
```

En otra terminal, crea un vehículo:

```bash
curl -i localhost:8080/api/vehicles -H 'Content-Type: application/json' -d '{"plate":"demo-01","name":"Camión de prueba","speedLimitKmh":60}'
```

La respuesta trae `deviceKey`. **Es la única vez que se muestra.** Si se pierde, no hay forma de recuperarla.

```bash
curl -i localhost:8080/api/vehicles
```

Para editar y desactivar, cambia `1` por el `id` que te devolvió el alta:

```bash
curl -i -X PUT localhost:8080/api/vehicles/1 -H 'Content-Type: application/json' -d '{"plate":"DEMO-01","name":"Furgón","speedLimitKmh":70,"active":true}'
```

```bash
curl -i -X DELETE localhost:8080/api/vehicles/1
```

## Una petición de punta a punta

`POST /api/vehicles` recorre estas piezas, todas en `vehicles/`:

| Paso | Archivo | Qué hace | En Flutter se parece a |
|---|---|---|---|
| 1 | `VehicleController` | Recibe el HTTP, valida el JSON y responde | La pantalla que recibe el evento |
| 2 | `VehicleService` | Aplica las reglas: normaliza la patente y genera la clave | El BLoC o caso de uso |
| 3 | `VehicleRepository` | Guarda y busca en la base | El repositorio |
| 4 | `Vehicle` | Representa una fila de la tabla | El modelo de datos |

Cada capa solo habla con la siguiente. El servicio no sabe nada de HTTP, así que se puede llamar desde otro lugar, como el simulador de la etapa 8.

## Los conceptos nuevos

**Anotaciones.** `@RestController`, `@Service`, `@Entity`: etiquetas que le dicen a Spring qué es cada clase. `@GetMapping("/{id}")` une una ruta con un método.

**Inyección por constructor.** `VehicleController` pide un `VehicleService` en su constructor y Spring se lo pasa. Nunca escribes `new VehicleService(...)`.

**Entidad y DTO.** `Vehicle` es la tabla. `VehicleRequests` y `VehicleResponse` son lo que entra y sale de la API (DTO). Están separados para que el cliente no pueda fijar el `id` ni ver `deviceKeyHash`. Un `record` es una clase inmutable de solo datos, parecida a una clase con `freezed`.

**Repositorio.** Es una interfaz sin código. Spring Data crea la implementación, y del nombre `findAllByOrderByPlate` deduce la consulta.

**Validación.** `@NotBlank` o `@Positive` declaran las reglas y `@Valid` las activa. Si fallan, el método no llega a ejecutarse.

**`@Transactional`.** Todo lo que hace el método se guarda junto o no se guarda nada. Además, si cambias una entidad dentro de la transacción, Hibernate la guarda solo: por eso `deactivate` no llama a `save`.

**Errores.** El servicio lanza `NotFoundException` o `ConflictException`, y `GlobalExceptionHandler` las convierte en una respuesta:

| Código | Cuándo |
|---|---|
| 200 / 201 / 204 | Correcto / creado / correcto sin contenido |
| 400 | Datos inválidos, con el detalle por campo en `errors` |
| 404 | El vehículo no existe |
| 409 | La patente ya está en uso |

Al repetir una patente verás en el log varios `WARN` de Hibernate, con textos como `duplicate key` y, al editar, `current transaction is aborted`. Es normal: la base rechaza el cambio, la transacción se deshace y el servicio responde 409.

## Decisiones que conviene entender

- **La base decide si la patente se repite.** Preguntar antes «¿existe?» no basta: dos peticiones simultáneas recibirían «no». La restricción `UNIQUE` no falla, y `saveAndFlush` hace que el error salte donde se puede capturar.
- **La clave del GPS se guarda como SHA-256.** Para contraseñas se usa BCrypt, que es lento a propósito. Aquí la clave son 32 bytes aleatorios, imposibles de adivinar, y hay que poder buscarla por su hash.
- **`DELETE` desactiva.** Las posiciones y alertas del vehículo seguirán apuntando a algo que existe.

## Los tests

`IntegrationTest` es la base común: todos comparten una aplicación y un PostGIS desechable. `VehicleIntegrationTest` usa `MockMvc`, que envía peticiones sin abrir un puerto, y `@Transactional` deshace los datos de cada test. Se corren con `./mvnw verify`.

## Para practicar

1. Envía `"speedLimitKmh":-5` y lee el campo `errors`.
2. En el alta, agrega `"active":false` y comprueba que el vehículo nace activo. ¿Por qué?
3. Quita `@Valid` del alta en el controlador, corre `./mvnw verify` y mira qué test falla. Después deshaz el cambio.

## Preguntas para comprobar lo aprendido

- ¿Por qué el controlador no devuelve directamente un `Vehicle`?
- ¿Qué pasaría si `update` usara `save` en vez de `saveAndFlush` y la patente estuviera repetida?
- ¿Por qué la clave no se puede recuperar?

## Lo que sigue

Etapa 3, **seguridad**: login, JWT, CORS restringido y Swagger.
