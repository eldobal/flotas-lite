# Etapa 7b: renovar la sesión

El access token dura una hora. Antes, al vencer, había que escribir la contraseña otra vez. Ahora el login entrega **dos** tokens:

- **accessToken**: va en cada petición, dura 1 hora.
- **refreshToken**: solo sirve para pedir un par nuevo. Dura 30 días desde su último uso.

## Probarlo

Reinicia la app con `./run.sh`. Ya está aplicada la migración `V2__refresh_tokens.sql`.

```bash
# 1. Login: recibes accessToken y refreshToken
curl -s localhost:8080/api/auth/login -H 'Content-Type: application/json' -d '{"email":"demo@flotas.dev","password":"TU_CLAVE_DEMO"}'

# 2. Renovar: el refreshToken anterior deja de servir a los 30 segundos
curl -s localhost:8080/api/auth/refresh -H 'Content-Type: application/json' -d '{"refreshToken":"PEGA_EL_REFRESH"}'

# 3. Cerrar sesión: el refreshToken deja de servir (204, aunque ya no exista)
curl -i localhost:8080/api/auth/logout -H 'Content-Type: application/json' -d '{"refreshToken":"PEGA_EL_REFRESH"}'
```

## Lo que hay que entender

**Dos tokens, dos vidas.** El access token es un JWT: el servidor no lo guarda, así que un logout no lo anula antes de que venza. El refresh token sí se guarda (solo su hash) y por eso se puede cerrar. Por eso el de larga duración es el que se revoca.

**Rotación: cada refresh token sirve una vez.** Al renovar, el token usado se marca y se entrega uno nuevo de la misma sesión. Si alguien copia un token y lo usa después, el servidor lo detecta porque ya está marcado como usado hace más de 30 segundos. En ese caso cierra toda la sesión, también el token nuevo, porque lo más probable es que alguien lo esté usando. Lo comprueba `renovarDaUnParNuevoYElViejoYaNoSirve`.

**Reintentar durante 30 segundos.** Si la respuesta de una renovación se pierde, la app solo tiene el token viejo. Durante 30 segundos desde su primer uso ese token entrega otro par en vez de cerrar la sesión. A cambio, un token robado también serviría en ese plazo. Lo comprueba `siSePierdeLaRespuestaSePuedeReintentar`.

**La sesión se cierra aunque la respuesta sea 401.** Ese cierre debe guardarse. Por eso el servicio usa `noRollbackFor`: si lanzara un error normal, la transacción se deshacería y el atacante seguiría teniendo la sesión.

**Renovar con dos peticiones a la vez.** La fila del token se bloquea mientras se renueva (`PESSIMISTIC_WRITE`). Si llegan dos peticiones con el mismo token, la segunda espera y recibe su propio par, por el plazo de 30 segundos. Aun así, la app no debe disparar dos renovaciones a la vez: pasado el plazo, la segunda **cierra la sesión**. En Flutter, un `QueuedInterceptor` de Dio se encarga de que sea así.

**Lo que no se puede anular.** Después de un logout, el access token que ya tenías sirve hasta que vence, como máximo una hora. Cambiar la clave o desactivar la cuenta sí anula los dos tokens al instante (etapa 15).

## En Flutter (Dio)

Un esquema del interceptor. Revisa los nombres con tu versión de `dio`:

```dart
class AuthInterceptor extends QueuedInterceptor {
  @override
  Future<void> onError(DioException err, ErrorInterceptorHandler handler) async {
    final esLogin = err.requestOptions.path.contains('/api/auth/');
    if (err.response?.statusCode != 401 || esLogin) {
      return handler.next(err);
    }
    final refresh = await storage.read(key: 'refreshToken');
    try {
      final r = await dio.post('/api/auth/refresh', data: {'refreshToken': refresh});
      await storage.write(key: 'accessToken', value: r.data['accessToken']);
      await storage.write(key: 'refreshToken', value: r.data['refreshToken']);
      err.requestOptions.headers['Authorization'] = 'Bearer ${r.data['accessToken']}';
      handler.resolve(await dio.fetch(err.requestOptions));
    } on DioException {
      await storage.deleteAll(); // sesión cerrada: a la pantalla de login
      handler.next(err);
    }
  }
}
```

Guarda el refresh token en `flutter_secure_storage`, no en `shared_preferences`.

## Para practicar

1. Renueva dos veces con el primer refresh token, primero seguidas y después esperando más de 30 segundos. ¿Qué respuesta recibes en cada caso, y qué pasa con el segundo token?
2. En `RefreshTokenService`, quita `noRollbackFor` y corre `./mvnw verify`. ¿Qué test falla y por qué?
3. Cambia `P30D` por `PT1M` en `application.yml`. Espera un minuto y prueba a renovar.

## Preguntas para comprobar lo aprendido

- ¿Por qué el access token no se puede anular, pero el refresh token sí?
- ¿Qué pasa si se pierde la respuesta de una renovación?
- ¿Por qué la limpieza de tokens vencidos corre de noche y no en cada petición?

## Lo que sigue

Etapa 8: el simulador de vehículos del perfil `demo`.
