# GasTrack Rocha — emisor GPS

## Rama de preparación para Megal Bridge

Esta rama mantiene Android como único emisor GPS. Los puntos se guardan primero en SQLite local y luego se envían en orden a la API de MegalWeb. Si no hay conexión, los registros permanecen en cola y se reintentan; cada punto lleva un `event_id` único para que el backend no duplique ubicaciones al reintentar.

### Destino de esta compilación
La URL del emisor está configurada hacia el Preview de Vercel de la rama `feature/bridge-postgres-20261217`. Es una compilación de prueba, no debe distribuirse como APK de producción hasta validar la conexión y cambiar el destino a `https://megalweb.vercel.app/api/postgres?table=gps_locations` después de integrar la rama web.

### Verificación
- Android guarda el punto antes de intentar enviarlo.
- El worker envía el punto más antiguo primero y lo elimina solo al recibir `ok: true`.
- El backend acepta `event_id` de forma idempotente y usa la hora de captura para el historial y la retención de 48 horas.
- La cola local tiene un límite de seguridad de 50.000 registros; revisar la notificación/logs si se alcanza.

No contiene el secreto del Megal Bridge. Ese secreto permanece exclusivamente en el servidor Vercel.
