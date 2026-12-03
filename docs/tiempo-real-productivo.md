# Tiempo real productivo

## Componentes implementados

- WebSocket STOMP autenticado con JWT.
- Canal privado de notificaciones por `Principal`.
- Outbox transaccional en PostgreSQL.
- Reintentos con backoff para eventos no publicados.
- Redis Pub/Sub opcional para sincronizar múltiples instancias.
- Web Push VAPID con suscripciones persistidas.
- Actuator para health, métricas y Prometheus.
- Script k6 para pruebas de conexiones WebSocket.

## Variables obligatorias de producción

```properties
INTEGRATIONS_REQUIRED=true
REALTIME_REDIS_ENABLED=true
REDIS_URL=redis://:CLAVE@redis-host:6379
WEBPUSH_ENABLED=true
WEBPUSH_SUBJECT=mailto:operaciones@dominio-real.com
WEBPUSH_PUBLIC_KEY=...
WEBPUSH_PRIVATE_KEY=...
```

Con `INTEGRATIONS_REQUIRED=true`, el backend se niega a iniciar si chat,
notificaciones o pagos quedan en modo mock, si faltan las claves VAPID, si Redis
no está habilitado o si las URLs de OAuth/webhook no usan HTTPS. Esto evita
desplegar accidentalmente una integración incompleta.

Las claves se deben cargar como secretos del proveedor de despliegue. Nunca deben
quedar en Git, issues o conversaciones.

Generación local de VAPID:

```bash
npx web-push generate-vapid-keys
```

## Migraciones SQL

Aplicar antes de iniciar la versión productiva:

```text
src/main/resources/db/realtime_outbox.sql
src/main/resources/db/push_subscriptions.sql
```

El outbox se guarda en la misma transacción que la notificación. Si Redis, WebSocket
o Web Push falla, el evento permanece pendiente y se reintenta automáticamente.

## Redis

El archivo `infra/docker-compose.realtime.yml` proporciona Redis con:

- Persistencia AOF.
- Contraseña obligatoria.
- Health check.
- Puerto no expuesto públicamente.

Cada instancia publica en el canal Redis configurado y entrega localmente sólo los
eventos correspondientes. El identificador de nodo evita duplicar el evento en el
nodo originador.

## Web Push

El frontend expone `pushNotificacionService.activar()` y `desactivar()`. La activación
requiere consentimiento del usuario y registra la suscripción en:

```http
GET    /notificaciones/push/public-key
POST   /notificaciones/push/subscription
DELETE /notificaciones/push/subscription?endpoint=...
```

Las suscripciones vencidas (`404`/`410`) se eliminan automáticamente.

## Observabilidad

Endpoints:

```text
/actuator/health
/actuator/metrics
/actuator/prometheus
```

Se deben proteger con autenticación de infraestructura y permitir únicamente el
acceso desde el sistema de monitoreo.

## HTTPS y WSS

Producción debe usar:

```text
https://frontend.dominio-real.com
wss://api.dominio-real.com/ws
```

El certificado TLS, CORS, DNS y el proxy inverso pertenecen al proveedor de
despliegue. El backend no debe exponerse con HTTP plano en Internet.

## Prueba de carga

Requiere k6:

```bash
k6 run -e JWT="$TOKEN" -e WS_URL="wss://api.dominio-real.com/ws" \
   -e ORIGIN="https://frontend.dominio-real.com" load-tests/realtime.js
```

Antes de liberar se recomienda verificar conexiones sostenidas, reconexiones,
latencia, mensajes duplicados y eventos pendientes en `realtime_outbox`.
