# Etapa 1: la base y los datos

Al terminar esta etapa la aplicación arranca, se conecta a PostgreSQL con PostGIS y crea sus tablas sola. Todavía no tiene endpoints: `http://localhost:8080` responde 404, y es lo esperado.

## Cómo correrlo

Prepara la terminal. Hay que hacerlo en cada ventana nueva:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export DOCKER_HOST="unix://$HOME/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

La primera línea elige Java 21. Las otras dos ayudan a Testcontainers a encontrar Colima, el motor de contenedores.

| Para | Comando |
|---|---|
| Encender Colima (tras reiniciar el Mac) | `colima start` |
| Levantar la base de datos | `docker compose up -d --wait db` |
| Correr la app (se detiene con Ctrl+C) | `./mvnw spring-boot:run` |
| Compilar y correr los tests | `./mvnw verify` |
| Entrar a la base con SQL | `docker compose exec db psql -U flotas` |
| Apagar la base, conservando los datos | `docker compose down` |
| Apagar Colima y liberar su memoria | `colima stop` |

## Si vienes de Flutter

| Aquí | En Flutter |
|---|---|
| `pom.xml` | `pubspec.yaml` |
| Maven (`./mvnw`) | `flutter pub` y `flutter build` |
| Maven Central | pub.dev |
| `src/main/java` | `lib/` |
| `src/test/java` | `test/` |
| `FlotasLiteApplication.main` | `main()` con `runApp()` |
| Contenedor de Spring | `get_it` o los providers |
| `target/` | `build/` |

## Las piezas, una por una

### `pom.xml`: qué usa el proyecto
Declara la versión de Java y las dependencias. Un **starter** es un paquete que agrupa todo lo necesario para una función: `spring-boot-starter-webmvc` trae el servidor web, el manejo de JSON y las rutas.

Casi ninguna dependencia lleva versión porque el bloque `<parent>` ya define versiones que funcionan juntas. `<scope>test</scope>` equivale a `dev_dependencies`.

### `FlotasLiteApplication.java`: el arranque
`@SpringBootApplication` hace tres cosas:

1. **Busca tus clases** en este paquete y sus subpaquetes. Por eso todo vivirá bajo `cl.baldovinos.flotas`.
2. **Configura automáticamente** lo que encuentra: ve el driver de PostgreSQL y prepara la conexión; ve el starter web y levanta Tomcat en el puerto 8080.
3. **Crea y conecta los objetos.** Es la *inyección de dependencias*: tú declaras qué necesita una clase y Spring se lo entrega. Cada objeto que Spring administra se llama **bean**.

### `application.yml`: la configuración
`${DB_URL:jdbc:postgresql://...}` significa «usa la variable de entorno `DB_URL` y, si no existe, este valor». Así el mismo código sirve en tu Mac y en producción. La contraseña `flotas` es solo para desarrollo local.

### `docker-compose.yml`: la base de datos
Un contenedor es un programa empaquetado con todo lo que necesita, sin instalarlo en tu Mac. Los datos viven en el volumen `db-data`, así que sobreviven al apagado.

### `V1__schema.sql`: las tablas
**Flyway** ejecuta los archivos de `db/migration` en orden y anota cuáles ya aplicó en la tabla `flyway_schema_history`.

**Regla importante:** una migración aplicada no se edita. Flyway detecta el cambio y la app no arranca. Para cambiar algo se agrega `V2__descripcion.sql`, con dos guiones bajos.

`ddl-auto: validate` hace que Hibernate compruebe que las clases Java coinciden con las tablas. Hoy no comprueba nada porque aún no hay clases de ese tipo (*entidades*); empezará en la etapa 2.

Decisiones que conviene entender:

- **`vehicles` repite la última posición.** El mapa la lee directo, sin recorrer el historial. El costo es mantener dos lugares al día.
- **`device_key_hash` guarda un hash, no la clave del GPS.** Si alguien roba la base, no obtiene claves utilizables.
- **`TIMESTAMPTZ`** representa un instante exacto, sin ambigüedad de zona horaria.
- **`geometry(Polygon, 4326)`** es un tipo de PostGIS: un polígono en coordenadas GPS. El orden es **longitud, latitud**, al revés de Google Maps.
- **Índice GIST:** descarta rápido las zonas lejanas en vez de revisar todas.
- **Los `CHECK`** son la última defensa: aunque el código falle, la base rechaza una latitud de 500.

### `SchemaIntegrationTest.java`: la prueba
**Testcontainers** levanta un PostGIS real y desechable solo para el test, distinto del de compose. `@ServiceConnection` le pasa a Spring la dirección de esa base.

Comprueba que las seis tablas existen y que PostGIS distingue un punto dentro de Providencia de uno fuera. `@Autowired` es la inyección de dependencias en acción: el test pide un `JdbcClient` y Spring se lo entrega.

## Para practicar

1. Entra a la base y ejecuta `\d vehicles` para ver la tabla.
2. Ejecuta `INSERT INTO positions (vehicle_id, lat, lng, speed_kmh, heading, recorded_at) VALUES (1, 500, 0, 0, 0, now());` y lee qué regla lo rechaza.
3. En el test, invierte longitud y latitud del punto de Providencia, córrelo y mira cómo falla. Después deshaz el cambio.

## Preguntas para comprobar lo aprendido

- ¿Por qué no se edita `V1__schema.sql` después de aplicarlo?
- ¿Por qué el test no usa H2, una base en memoria?
- ¿Qué ganamos y qué perdemos al repetir la última posición en `vehicles`?

## Lo que sigue

Etapa 2, **vehículos**: la primera entidad, repositorio, servicio y controlador, que es el patrón que repetiremos en el resto del proyecto.
