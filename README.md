# Flotas Lite

[![CI](https://github.com/eldobal/flotas-lite/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/eldobal/flotas-lite/actions/workflows/ci.yml)

API para seguir una flota de vehículos en vivo. Recibe posiciones GPS, detecta cuándo un vehículo entra o sale de una zona, supera su límite de velocidad o pierde la señal, y avisa en tiempo real.

Su cliente es [**flotas-lite-app**](https://github.com/eldobal/flotas-lite-app), una app Flutter para Android e iOS.

> 🇬🇧 Real-time fleet tracking API built with Spring Boot, PostGIS and WebSocket: GPS ingestion, geofence detection, trips, alerts and role-based access. The mobile client is a [Flutter app](https://github.com/eldobal/flotas-lite-app).

<p align="center">
  <img src="docs/demo.gif" width="280" alt="Demo: los vehículos se mueven en el mapa, uno entra a una geocerca, otro sale y supera su límite, y llegan las alertas">
</p>

<p align="center"><sub>Datos simulados, con el movimiento acelerado.</sub></p>

| Mapa en vivo | Recorrido de un viaje | Alertas |
|:---:|:---:|:---:|
| <img src="https://raw.githubusercontent.com/eldobal/flotas-lite-app/main/docs/capturas/mapa.jpg" width="200" alt="Mapa de Santiago con dos vehículos y una geocerca"> | <img src="https://raw.githubusercontent.com/eldobal/flotas-lite-app/main/docs/capturas/recorrido.jpg" width="200" alt="Recorrido de un viaje en el mapa"> | <img src="https://raw.githubusercontent.com/eldobal/flotas-lite-app/main/docs/capturas/alertas.jpg" width="200" alt="Lista de alertas pendientes"> |

<sub>Pantallas de la app con datos de ejemplo.</sub>

## Cómo funciona

```mermaid
flowchart TB
  GPS["GPS del vehículo"] -->|"HTTP + clave del dispositivo"| T["Telemetría"]
  T --> DB[("PostgreSQL<br/>+ PostGIS")]
  T -->|evento| A["Geocercas y alertas"]
  A --> DB
  T -->|"al confirmar"| L["Tiempo real"]
  A -->|"al confirmar"| L
  A -->|"al confirmar"| M["Correo"]
  L -->|"STOMP sobre WebSocket"| App["App Flutter"]
  App -->|"REST + JWT"| API["API REST"]
  API --> DB
```

## Decisiones técnicas

- **Geocercas en PostGIS, no en Java.** La base resuelve qué zonas contienen cada punto, con un índice espacial. La salida se avisa a más de 30 metros del borde, para que el ruido del GPS no repita alertas.
- **Avisar solo lo que se guardó.** Las alertas de geocerca y velocidad se crean en la misma transacción que la lectura. El WebSocket y el correo salen después de confirmarla, así nadie recibe un aviso de algo que no quedó en la base.
- **Sesiones que se pueden cerrar.** Cada renovación cambia el refresh token, que se guarda como hash. Si uno ya usado reaparece pasados 30 segundos, se cierra toda la sesión.
- **Permisos cerrados por defecto.** Una ruta nueva es solo del administrador hasta que se abra. El conductor ve únicamente su vehículo, también por WebSocket.
- **Tests contra una base real.** Los de integración usan PostGIS en Testcontainers, no una base en memoria.

## Stack

- Java 21 (la imagen de Docker se ejecuta con Java 25), Spring Boot 4.2, Spring Security con JWT
- PostgreSQL 17 con PostGIS, migraciones con Flyway
- WebSocket con STOMP
- JUnit y Testcontainers, GitHub Actions
- Docker Compose, Caddy (HTTPS) y Prometheus

## Requisitos

- Java 21 (`java -version`)
- Docker. En Mac, [Colima](https://github.com/abiosoft/colima) funciona bien:

```bash
brew install colima docker docker-compose
colima start --cpu 2 --memory 4 --vm-type vz --vz-rosetta
```

Si los tests no encuentran Docker en Colima, define estas variables antes de correrlos:

```bash
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

## Correrlo

**Todo en Docker** (base y API):

```bash
export JWT_SECRET=$(openssl rand -base64 32)
docker compose up -d --build
```

La API queda en `http://localhost:8080`. Para cargar los vehículos simulados y el usuario demo, agrega `SPRING_PROFILES_ACTIVE=demo` y `DEMO_PASSWORD`.

**Primer administrador:** sin el perfil `demo`, define `ADMIN_EMAIL` y `ADMIN_PASSWORD` (12 caracteres o más) en el primer arranque. La cuenta se crea solo si no hay ningún administrador; después puedes quitar ambas variables. El usuario demo también es administrador.

**Base en Docker y app desde Maven** (para desarrollar con recarga manual):

```bash
docker compose up -d --wait db
./run.sh
```

`run.sh` usa Java 21, crea un `JWT_SECRET` nuevo si no defines uno y una `DEMO_PASSWORD` para el usuario demo, que muestra al arrancar. Arranca con el perfil `demo`.

**Historial:** las posiciones de más de 30 días se borran cada noche. Para cambiar el plazo, edita `app.positions.retention` en `application.yml` (mínimo `P1D`).

**Avisos** (apagados si no se configuran):

| Variable | Para qué |
|---|---|
| `NOTIFY_EMAIL_TO` | Destinatarios del correo, separados por comas |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT` | Servidor SMTP (en compose, por defecto Mailpit) |
| `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `SMTP_AUTH`, `SMTP_STARTTLS` | Para un SMTP real |

En `application.yml` se ajustan `app.notifications.cooldown` (15 min entre avisos iguales) y `app.alerts.no-signal-after` (5 min sin lecturas).

## Publicarlo

`docker-compose.prod.yml` agrega HTTPS con Caddy y una copia diaria de la base, y cierra Swagger y el puerto de PostgreSQL. Necesitas un servidor con Docker y un dominio que apunte a él, con los puertos 80 y 443 abiertos.

1. Guarda en un archivo `.env` junto al compose: `DOMINIO`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_EMAIL` y `ADMIN_PASSWORD`.
2. Arranca:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
   ```

- **Clave de la base:** `DB_PASSWORD` solo se aplica al crear la base. En una que ya existe, cámbiala antes con `ALTER USER flotas PASSWORD '...'`.
- **Copias:** quedan 14 días en `respaldos/`, en el mismo servidor. Cópialas también a otro lugar. Para restaurar una en una base vacía:

  ```bash
  docker compose -f docker-compose.yml -f docker-compose.prod.yml exec respaldo pg_restore -d flotas --clean --if-exists /respaldos/ARCHIVO.dump
  ```

## Probarlo

- **Tests:** `./mvnw verify` (necesita Docker, para la base de Testcontainers).
- **Swagger** (solo en local): `http://localhost:8080/swagger-ui.html`. Inicia sesión con `POST /api/auth/login` y pulsa **Authorize**. En el perfil `demo`, el usuario es `demo@flotas.dev` con clave `TU_CLAVE_DEMO`.
- **Clave GPS de un vehículo demo** (para `POST /api/telemetry`, cabecera `X-Device-Key`): se calcula con la misma `DEMO_PASSWORD`:

  ```bash
  printf "demo-%s\n" "$(printf SIM-001 | openssl dgst -sha256 -hmac "$DEMO_PASSWORD" | awk '{print $NF}')"
  ```

- **Tiempo real:** `node tools/escuchar.mjs demo@flotas.dev TU_CLAVE_DEMO` muestra las posiciones y alertas en la terminal.

## Endpoints

| Método y ruta | Para qué | Acceso |
|---|---|---|
| `POST /api/auth/login` | Iniciar sesión: entrega access token, refresh token, rol y vehículo | Público |
| `POST /api/auth/refresh` | Cambiar un refresh token por un par nuevo | Público |
| `POST /api/auth/logout` | Cerrar la sesión del refresh token | Público |
| `GET /api/auth/me` | Consultar el rol y el vehículo propios en este momento | Admin y conductor |
| `PUT /api/auth/password` | Cambiar la clave propia; exige la actual y cierra todas las sesiones | Admin y conductor |
| `GET/POST /api/users` | Listar y crear usuarios | Admin |
| `PUT /api/users/{id}` | Editar nombre, rol, vehículo y estado; los usuarios se desactivan, no se borran | Admin |
| `PUT /api/users/{id}/password` | Restablecer la clave de otro usuario | Admin |
| `GET/POST /api/vehicles` | Listar y crear vehículos (al crear, devuelve la clave GPS una vez) | Admin; el conductor lista solo el suyo |
| `GET/PUT/DELETE /api/vehicles/{id}` | Ver, editar y desactivar un vehículo | Admin; el conductor solo ve el suyo |
| `GET /api/vehicles/{id}/positions` | Historial, del más nuevo al más antiguo (`from`, `to`, `limit`, `before`+`beforeId`) | Admin; conductor, solo su vehículo |
| `GET /api/vehicles/{id}/trips` | Viajes, paradas y distancia (`from`, `to`; máximo 7 días) | Admin; conductor, solo su vehículo |
| `POST /api/telemetry` | Recibir una posición del GPS (cabecera `X-Device-Key`) | Clave GPS |
| `POST /api/telemetry/batch` | Recibir hasta 200 lecturas acumuladas | Clave GPS |
| `GET/POST /api/geofences` | Listar y crear geocercas | Admin |
| `GET/PUT/DELETE /api/geofences/{id}` | Ver, editar y desactivar una geocerca | Admin |
| `GET /api/alerts` | Alertas (`?open=true` solo las no vistas). `occurredAt` es cuándo pasó; `createdAt`, cuándo llegó | Admin; conductor, solo su vehículo |
| `POST /api/alerts/{id}/acknowledge` | Marcar una alerta como vista | Admin |
| `POST /api/alerts/acknowledge` | Marcar varias alertas como vistas (`{"ids": [...]}`, hasta 500) | Admin |
| `POST /api/vehicles/{id}/device-key` | Generar una clave GPS nueva; la anterior deja de funcionar | Admin |
| `/ws` (STOMP) | Toda la flota: `/topic/fleet` y `/topic/alerts`, solo lectura | Admin, JWT en CONNECT |
| `/ws` (STOMP) | Un vehículo: `/topic/vehicles/{id}/positions` y `/topic/vehicles/{id}/alerts` | Admin; conductor, solo su vehículo |

Hay dos roles: administrador (`ADMIN`) y conductor (`DRIVER`). Sin permiso, la API responde 403. Una ruta nueva es solo del administrador hasta que se abra en `SecurityConfig`.

Al cambiar la clave, el rol, el vehículo o el estado de un usuario se cierran sus conexiones WebSocket. La app vuelve a conectar, consulta `GET /api/auth/me` y se suscribe según la respuesta. Solo si el servidor rechaza su token llama a `/api/auth/refresh`; si eso también responde 401, hay que volver a iniciar sesión.

Una alerta llega por su tema al crearse y otra vez al reconocerla, con `acknowledgedAt`: el cliente la reemplaza por su `id`.

**Cuándo se avisa:** al entrar a una geocerca, y al salir cuando el vehículo se aleja más de 30 metros (así el ruido del GPS en el borde no repite avisos). Un exceso de velocidad avisa cada 5 minutos mientras siga.

**Login:** 5 claves malas para un correo desde una IP lo bloquean 15 minutos desde esa IP; 50 fallos desde una IP la bloquean entera.

**Salud y métricas:** en otro puerto, `http://localhost:8081/actuator/health` y `/actuator/prometheus`. No llevan autenticación: ese puerto no se publica en internet. Para guardar el historial y graficarlo con Prometheus en `http://localhost:9090`: `docker compose --profile metrics up -d --build`. Detalle en la [etapa 14](docs/etapa-14.md).

## Estructura

```
src/main/java/cl/baldovinos/flotas/
  auth/        login, sesiones, usuarios y roles
  vehicles/    vehículos y sus claves GPS
  telemetry/   recepción de posiciones e historial
  geofences/   polígonos en PostGIS y detección de entradas y salidas
  alerts/      alertas de geocerca, velocidad y sin señal
  notifications/  correo de las alertas
  metrics/     contadores de lecturas y alertas
  live/        envío en tiempo real por WebSocket
  simulator/   vehículos simulados del perfil demo
  config/      seguridad, WebSocket, Swagger
  common/      errores en formato Problem Details (RFC 9457)
```

## Guías

1. [Base y datos](docs/etapa-1.md)
2. [Vehículos](docs/etapa-2.md)
3. [Seguridad](docs/etapa-3.md)
4. [Telemetría](docs/etapa-4.md)
5. [Geocercas](docs/etapa-5.md)
6. [Alertas](docs/etapa-6.md)
7. [Tiempo real](docs/etapa-7.md)
7b. [Renovar la sesión](docs/etapa-7b.md)
8. [Demo y simulador](docs/etapa-8.md)
9. [Historial por fechas y paginado](docs/etapa-9.md)
10. [Lecturas por lote](docs/etapa-10.md)
11. [Viajes, paradas y distancia](docs/etapa-11.md)
12. [Alerta «sin señal»](docs/etapa-12.md)
13. [Notificaciones por correo](docs/etapa-13.md)
14. [Métricas y salud](docs/etapa-14.md)
15. [Usuarios, roles y permisos](docs/etapa-15.md)

## Integración continua

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) corre los tests y construye la imagen en cada push y pull request.
