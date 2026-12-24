# Flotas Lite, etapa 13: notificaciones por correo

Las alertas ya se guardaban y se veían en vivo. Ahora también pueden llegar por correo a quien no está mirando la pantalla.

## Cómo está armado

[NotificationPort](../src/main/java/cl/baldovinos/flotas/alerts/NotificationPort.java) tiene dos adaptadores: el log y el correo ([EmailNotificationAdapter](../src/main/java/cl/baldovinos/flotas/notifications/EmailNotificationAdapter.java)). [AlertNotifier](../src/main/java/cl/baldovinos/flotas/alerts/AlertNotifier.java) los recibe como lista.

- **Después del commit y en otro hilo** (`@Async`): un SMTP lento no frena al GPS.
- **Un canal que falla no corta a los demás.**
- **Freno:** un aviso por vehículo y tipo cada 15 minutos. Sin él, el simulador mandaría miles de correos al día. Las alertas se siguen guardando todas. Dos geocercas distintas del mismo vehículo comparten el freno.
- El correo está apagado hasta que pongas destinatarios en `NOTIFY_EMAIL_TO`.

## Probar sin enviar nada

```bash
NOTIFY_EMAIL_TO=jefe@ejemplo.test docker compose --profile mail up -d --build
```

Los correos aparecen en `http://localhost:8025` (Mailpit). Para un SMTP real, define `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, usuario, clave, `SMTP_AUTH=true` y `SMTP_STARTTLS=true`.

## Límites

- El freno empieza antes de enviar: si el SMTP falla, los avisos de ese tipo para ese vehículo quedan callados los 15 minutos. El aviso fallido no se reintenta.
- Los avisos pendientes viven en memoria: se pierden si la app se reinicia. Lo que lo resuelve es una tabla *outbox*.

## Preguntas para comprobar lo aprendido

- ¿Por qué el aviso se envía después del commit y no antes?
- ¿Qué pasaría con el freno si hubiera dos instancias de la app?
