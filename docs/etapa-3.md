# Etapa 3: seguridad

Ahora la API pide identificarse. Hay login con correo y contraseña, un token JWT que la app envía en cada petición, CORS limitado a los orígenes que tú configures, Swagger para probar y un WebSocket que también exige el token.

> **Cambio para la app Flutter:** todas las rutas de `/api/**` (salvo el login) responden 401 sin token. Desde ahora la app debe guardar el `accessToken` y enviarlo en cada petición.

## Antes de arrancar: el secreto

El JWT se firma con una clave secreta. La app **no arranca** sin ella, o si tiene menos de 32 caracteres. Genera una y expórtala en cada terminal:

```bash
export JWT_SECRET=$(openssl rand -base64 32)
```

Si cambias el secreto, los tokens emitidos antes dejan de valer. Por eso conviene usar siempre el mismo.

Para crear la cuenta de prueba, arranca con el perfil `demo`:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

Cuenta: `demo@flotas.dev` / `TU_CLAVE_DEMO`.

## Probarlo

Con la app corriendo:

```bash
curl -i localhost:8080/api/vehicles
```

Responde **401**: falta el token.

```bash
curl -s localhost:8080/api/auth/login -H 'Content-Type: application/json' -d '{"email":"demo@flotas.dev","password":"TU_CLAVE_DEMO"}'
```

Copia el valor de `accessToken` y úsalo:

```bash
curl -i localhost:8080/api/vehicles -H 'Authorization: Bearer PEGA_EL_TOKEN_AQUI'
```

Ahora responde **200**. Para Swagger, abre `http://localhost:8080/swagger-ui.html`, pulsa **Authorize** y pega el token.

## Un login de punta a punta

1. **[AuthController](src/main/java/cl/baldovinos/flotas/auth/AuthController.java)** recibe el correo y la contraseña. `@Valid` rechaza campos vacíos antes de tocar la base.
2. **[AuthService](src/main/java/cl/baldovinos/flotas/auth/AuthService.java)** busca el usuario y compara la contraseña con su hash.
3. Si todo calza, emite el JWT firmado con la clave, válido una hora.
4. En cada petición siguiente, **[SecurityConfig](src/main/java/cl/baldovinos/flotas/config/SecurityConfig.java)** lee la cabecera `Authorization`, valida la firma y el vencimiento, y deja pasar la petición.

Lo importante: el servidor **no guarda sesiones**. Toda la información que necesita viene dentro del token, firmado. Por eso puede escalar a varias instancias sin compartir memoria.

> **Desde la etapa 15**, cada petición también consulta al usuario en la base, para que un cambio de clave o una cuenta desactivada anulen el token al instante. Sigue funcionando con varias instancias: el dato está en la base, no en la memoria.

## Por qué el mensaje de error es el mismo

Si la contraseña está mal y si el correo no existe, la respuesta es idéntica: `Correo o contraseña incorrectos`. Así nadie puede usar la API para descubrir qué correos están registrados.

Hay un detalle más fino: cuando el correo no existe, la API igual compara la contraseña contra un hash falso. Sin eso, responder más rápido en un caso revelaría el correo.

## Por qué contraseñas con BCrypt y claves de GPS con SHA-256

- **Contraseñas (BCrypt):** las elige una persona, así que son predecibles. BCrypt es lento a propósito, para que probar millones de combinaciones sea caro.
- **Claves del GPS (SHA-256):** son 32 bytes aleatorios, imposibles de adivinar. Aquí la lentitud no aporta nada, y necesitamos buscar la clave por su hash en cada lectura.

## El WebSocket

**[WebSocketConfig](src/main/java/cl/baldovinos/flotas/config/WebSocketConfig.java)** abre `/ws`. El navegador no puede enviar cabeceras al abrir un WebSocket, así que el token viaja en el primer mensaje STOMP, `CONNECT`, y **[StompAuthInterceptor](src/main/java/cl/baldovinos/flotas/config/StompAuthInterceptor.java)** lo valida allí. Sin token válido, la conexión se rechaza. Suscribirse a un tema sin sesión también se rechaza.

Esta etapa solo crea la protección. En la etapa 7 se enviarán posiciones y alertas por ese canal.

## Decisiones que conviene conocer

- **El token vence en una hora y no hay renovación.** Pasada la hora, la app debe pedir otro login. La renovación (refresh tokens) queda para más adelante.
- **Una conexión WebSocket abierta sigue viva aunque su token venza.** Solo se valida al conectar. Está marcado en el código como pendiente.
- **No hay límite de intentos de login.** Alguien podría probar contraseñas sin freno. Se agregará si la app sale a internet.
- **CORS solo afecta a navegadores.** La app Flutter nativa no lo necesita, y cualquiera puede llamar a la API con `curl`. Por eso la protección real es el token, no CORS.

## Las pruebas

`AuthIntegrationTest` cubre el login, el mensaje único de error, los tokens inválidos, vencidos o firmados con otra clave, CORS y la documentación. `WebSocketIntegrationTest` cubre la conexión con token, el rechazo sin token y la entrega de mensajes a un tema. Correrlas todas:

```bash
./mvnw verify
```

## Para practicar

1. Inicia la app sin `JWT_SECRET` y lee el error. ¿Qué propiedad lo señala?
2. Decodifica el token en [jwt.io](https://jwt.io) (solo como lectura, nunca pegues un token real de producción). ¿Qué ves en `sub` y `exp`?
3. Cambia `ttl` a `PT1M`, reinicia, y observa cómo el token vence al minuto.

## Preguntas para comprobar lo aprendido

- ¿Por qué el servidor no guarda una lista de sesiones activas?
- ¿Por qué el WebSocket valida el token en `CONNECT` y no en el handshake?
- Si alguien roba la base de datos, ¿qué puede hacer con las contraseñas? ¿Y con las claves del GPS?

## Lo que sigue

Etapa 4, **telemetría**: recibir posiciones de los GPS con su clave de dispositivo, guardar el historial y actualizar la última posición.
