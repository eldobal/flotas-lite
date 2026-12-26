# Flotas Lite, etapa 15: usuarios, roles y permisos

Hasta ahora, cualquiera con cuenta podía hacer todo. Ahora hay dos roles: el **administrador** gestiona la flota y el **conductor** solo ve su vehículo.

| | Administrador (`ADMIN`) | Conductor (`DRIVER`) |
|---|---|---|
| Vehículos, historial y viajes | Todos; crea y edita | Solo el suyo, sin editar |
| Alertas | Todas; las marca como vistas | Solo las de su vehículo |
| Geocercas y usuarios | Sí | No (403) |
| Tiempo real | Toda la flota | Solo los dos temas de su vehículo |
| Cambiar su propia clave | Sí | Sí |

Un conductor tiene como máximo un vehículo. Dos conductores pueden compartir el mismo.

## Al actualizar

- La migración `V8__roles.sql` convierte en administradores a los usuarios que ya existían, para que nadie pierda el acceso.
- Los access tokens antiguos no traen la versión del usuario: dan 401 una vez y la app los renueva sola.
- En una base vacía, `ADMIN_EMAIL` y `ADMIN_PASSWORD` crean el primer administrador al arrancar.

## Probarlo

Con el perfil `demo` (`./run.sh`), entra como administrador y guarda el `accessToken` de la respuesta:

```bash
curl -s localhost:8080/api/auth/login -H 'Content-Type: application/json' -d '{"email":"demo@flotas.dev","password":"TU_CLAVE_DEMO"}'
```

```bash
ADMIN=PEGA_EL_ACCESS_TOKEN
```

Busca el `id` de un vehículo y crea un conductor con él:

```bash
curl -s localhost:8080/api/vehicles -H "Authorization: Bearer $ADMIN"
```

```bash
curl -s localhost:8080/api/users -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d '{"email":"ana@flotas.dev","name":"Ana","password":"clave-inicial-de-ana","role":"DRIVER","vehicleId":1}'
```

Entra como Ana. La respuesta trae `role` y `vehicleId`:

```bash
curl -s localhost:8080/api/auth/login -H 'Content-Type: application/json' -d '{"email":"ana@flotas.dev","password":"clave-inicial-de-ana"}'
```

```bash
ANA=PEGA_EL_ACCESS_TOKEN_DE_ANA
```

Ana recibe solo su vehículo, y 403 al pedir las geocercas:

```bash
curl -s localhost:8080/api/vehicles -H "Authorization: Bearer $ANA"
```

```bash
curl -i localhost:8080/api/geofences -H "Authorization: Bearer $ANA"
```

Ana cambia su clave (204). Su token deja de servir en ese momento: repite la lista de vehículos y verás 401.

```bash
curl -i -X PUT localhost:8080/api/auth/password -H "Authorization: Bearer $ANA" -H 'Content-Type: application/json' \
  -d '{"currentPassword":"clave-inicial-de-ana","newPassword":"la-clave-nueva-de-ana"}'
```

Para editar a Ana se envían **todos** los campos. Sin `vehicleId`, queda sin vehículo. Cambia el `2` por su `id`:

```bash
curl -s -X PUT localhost:8080/api/users/2 -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d '{"name":"Ana","role":"DRIVER","vehicleId":null,"active":true}'
```

## Lo que hay que entender

**401 y 403 no son lo mismo.** 401: no sé quién eres, inicia sesión o renueva. 403: sé quién eres, pero no puedes. Ante un 403, la app no debe renovar el token: recibiría la misma respuesta.

**Cerrado por defecto.** [SecurityConfig](../src/main/java/cl/baldovinos/flotas/config/SecurityConfig.java) enumera lo que puede hacer un conductor; todo lo demás exige ser administrador. Si alguien agrega un endpoint y olvida los permisos, queda cerrado. `PermissionsIntegrationTest` recorre todas las rutas reales de la API para comprobarlo.

**Lo ajeno y lo inexistente responden igual.** Un conductor recibe 403 tanto con el vehículo de otro como con un id que no existe. Un 404 en el segundo caso le diría qué ids existen.

**El rol no va en el JWT.** El token solo dice quién es el usuario (`uid`) y qué versión tenía (`ver`). El rol y el vehículo se leen de la base en cada petición, así que quitarle un vehículo a alguien se aplica al instante. Cuesta una consulta por clave primaria en cada petición.

**La versión anula los tokens.** Un JWT no se puede borrar: el servidor no lo guarda. En su lugar, cada usuario tiene un `token_version`. Cambiar la clave o desactivar la cuenta suma uno, y todos los tokens con el número anterior dejan de servir, también los de renovación. Como el número no baja, reactivar la cuenta no revive sesiones viejas.

**El WebSocket hay que cerrarlo.** Una petición HTTP se revisa cada vez; una conexión abierta, no. Al cambiar la clave, el rol, el vehículo o el estado, [UserService](../src/main/java/cl/baldovinos/flotas/auth/UserService.java) publica un `AccessChangedEvent` y [LiveSessions](../src/main/java/cl/baldovinos/flotas/live/LiveSessions.java) cierra las conexiones de esa persona, después del commit. Esto vale para una sola instancia: con varias, cada una solo conoce sus conexiones.

**Siempre queda un administrador.** Nadie puede quitarse su propio rol ni desactivarse. Pero si Ana y Luis son los únicos administradores y se quitan el rol a la vez, cada petición es válida por separado. Por eso editar un usuario bloquea antes las filas de los administradores: la segunda petición espera, ve que su autor ya no lo es y recibe 403.

**La clave actual equivocada responde 400.** Con un 401, la app renovaría el token y reintentaría, y cada error contaría doble para el bloqueo. Son 5 intentos en 15 minutos, compartidos con el login: con un token robado no se puede adivinar la clave.

**Un máximo de 72 bytes.** BCrypt no acepta más. Son bytes, no caracteres: una «ñ» ocupa dos.

## En Flutter

- Usa el `role` del login o de la renovación para decidir qué pantallas mostrar. Es solo comodidad: el permiso lo decide el servidor.
- El administrador escucha `/topic/fleet` y `/topic/alerts`. El conductor, `/topic/vehicles/{vehicleId}/positions` y `/topic/vehicles/{vehicleId}/alerts`. Si `vehicleId` es `null`, no te suscribas a nada.
- En cada conexión del WebSocket, consulta `GET /api/auth/me` y suscríbete según la respuesta: su vehículo puede ser otro. Con el tema anterior, el servidor volvería a cerrar la conexión, una y otra vez.
- Consúltalo **después** de conectar y antes de suscribirte. Si el acceso cambia más tarde, el servidor cierra la conexión y todo empieza de nuevo. Si lo consultaras antes de conectar, un cambio justo en medio podría pasar inadvertido.
- No llames a `/api/auth/refresh` en cada reconexión, solo si el servidor rechaza el token. Con mala señal, la respuesta puede perderse; si la app reintenta con el mismo refresh token pasados 30 segundos, el servidor lo toma por robado y cierra la sesión.
- Después de cambiar la clave, lleva al usuario al login.

## Para practicar

1. En `SecurityConfig`, cambia `.anyRequest().hasRole("ADMIN")` por `.anyRequest().authenticated()` y corre `./mvnw verify`. ¿Qué test falla y qué ruta nombra?
2. En `UserRepository`, quita el `@Lock` de `lockActiveAdmins`. ¿Qué test lo detecta?
3. Desactiva a Ana con una conexión WebSocket abierta. ¿Qué ve su app? ¿Y al intentar renovar?

## Preguntas para comprobar lo aprendido

- ¿Por qué no se guarda el rol dentro del JWT, si ahorraría una consulta?
- ¿Por qué los usuarios se desactivan en vez de borrarse?
- Con dos instancias de la app, ¿qué partes de esta etapa siguen funcionando y cuáles no?
