# AppointMee · Integración de pagos

## 1. Alcance

Esta documentación describe la integración de pagos definida para la primera versión
de AppointMee:

- País: Argentina.
- Moneda: pesos argentinos (`ARS`).
- Checkout: Mercado Pago Checkout Pro.
- Modelo: Marketplace / Split Payments 1:1.
- Vinculación de cada local: OAuth.
- Comisión de AppointMee: 10 % mediante `marketplace_fee`.
- Liquidación: se prepara automáticamente y requiere aprobación manual.
- Ambiente actual: completamente simulado para la tesis.

El sistema no utiliza dinero real mientras `MP_MOCK=true` y `MP_OAUTH_MOCK=true`.

## 2. Arquitectura

### Backend

La lógica de negocio depende de puertos internos:

- `PaymentGateway`: creación y consulta de cobros.
- `PayoutProvider`: liquidaciones y reembolsos.
- `FinancialOperationService`: ledger financiero append-only.

Los adaptadores externos no se mezclan con el dominio:

- `MercadoPagoSandboxAdapter`: adapta Mercado Pago Checkout Pro.
- `MercadoPagoSimulatedApi`: proveedor HTTP simulado en memoria.
- `MockPayoutAdapter`: liquidación simulada persistida.

La implementación REST de Mercado Pago solo se activa explícitamente con:

```properties
app.pagos.mercadopago.mock=false
```

### Persistencia

El modelo principal utiliza estas tablas:

- `pagos`: cobro centralizado y sus estados.
- `payment_configurations`: configuración de Mercado Pago por sucursal.
- `payment_transactions`: transacciones devueltas por el proveedor.
- `payment_webhook_events`: outbox e idempotencia de webhooks.
- `payment_releases`: órdenes de liquidación y reembolsos.
- `payout_operations`: resultados del adaptador de liquidaciones.
- `financial_operations`: auditoría financiera encadenada por hash.

El script de referencia es:

```text
src/main/resources/db/pagos_centralizados.sql
```

## 3. Flujo de checkout

1. El cliente solicita:

   ```http
   POST /pagos/{turnoId}
   ```

2. El backend verifica que:
   - El cliente sea dueño del turno.
   - El turno esté pendiente.
   - Exista una configuración de pago para la sucursal.

3. Se reutiliza un checkout existente mediante:

   ```text
   pago-turno-{turnoId}
   ```

4. Se crea una preferencia Checkout Pro con:
   - Importe del servicio.
   - Moneda `ARS`.
   - Referencia externa del turno.
   - `X-Idempotency-Key`.
   - Cuenta lógica de la sucursal.
   - `marketplace_fee` equivalente al 10 %.

5. El backend persiste el pago y devuelve `init_point`.

En modo simulado, la preferencia se genera en memoria y no se realiza ninguna
llamada de red.

## 4. OAuth por sucursal

Cada sucursal tiene su propia configuración en `payment_configurations`.

### Iniciar vinculación

```http
GET /pagos/mercadopago/oauth/{sucursalId}/authorize
```

Respuesta:

```json
{
  "authorizationUrl": "..."
}
```

El backend genera un `state` temporal con vencimiento de 10 minutos.

### Callback

```http
GET /pagos/mercadopago/oauth/callback?sucursal_id=1&state=...&code=...
```

El callback:

- Verifica que el `state` corresponda a la sucursal.
- Verifica que no haya expirado.
- Rechaza códigos vacíos.
- Consume el estado OAuth.
- Marca la cuenta sandbox como vinculada.

En modo simulado no se guardan tokens. Se registra únicamente un identificador
lógico como `sandbox-account-{sucursalId}`.

## 5. Estados financieros

### Estado del cobro

```text
CREATED
AUTHORIZED
CAPTURED
FAILED
CANCELED
REFUNDED
CHARGED_BACK
```

### Estado de liquidación

```text
NOT_DUE
HELD_POLICY
RELEASE_PENDING
RELEASED
REFUND_PENDING
REFUNDED
```

El estado del cobro y el estado de liquidación son independientes.

Ejemplo:

```text
CAPTURED + HELD_POLICY
```

significa que Mercado Pago confirmó el cobro, pero el dinero todavía no fue
liquidado al local.

## 6. Webhooks y outbox

Endpoint:

```http
POST /pagos/webhook
```

El endpoint:

1. Valida la firma.
2. Extrae el identificador del pago.
3. Deduplica por proveedor y evento.
4. Persiste el evento.
5. Responde rápidamente.

El procesamiento posterior lo realiza `WebhookOutboxProcessor`, que:

- Consulta el estado del pago.
- Actualiza el turno.
- Actualiza el pago centralizado.
- Registra el asiento correspondiente.
- Reintenta hasta cinco veces.
- Evita guardar secretos o payloads completos en errores.

## 7. Liquidaciones

Cuando un turno pasa a `REALIZADO`:

1. Se crea una orden `PENDING`.
2. El pago pasa a `RELEASE_PENDING`.
3. No se transfiere dinero automáticamente todavía.
4. Un empleador o administrador aprueba mediante:

   ```http
   POST /pagos/{pagoId}/payout
   ```

5. Solo si `PayoutProvider` devuelve `PAID`, la orden pasa a `RELEASED`.

La aprobación manual es obligatoria para todas las liquidaciones.

La interfaz extensible es:

```java
com.gg.turnlook.features.payment.PayoutProvider
```

La implementación actual es `MockPayoutAdapter`. No mueve dinero real.

## 8. Reembolsos y políticas

### Cancelación del cliente

- Permitida hasta 3 horas antes de la reserva.
- Después de ese límite, no se permite automáticamente.
- El profesional puede cancelar manualmente una reserva según la política de la plataforma.

### Inasistencia

- El cliente pierde el importe.
- El profesional queda protegido por la política de la plataforma.

### Reembolsos

- No se permiten reembolsos parciales.
- El reembolso aprobado devuelve el importe completo.
- La comisión se considera dentro del importe total gestionado.
- Las claves de idempotencia evitan reembolsos duplicados.
- Cada reembolso queda registrado en `payment_releases` y en el ledger.

Endpoint:

```http
POST /pagos/{pagoId}/refund
```

## 9. Configuración `.env`

Ejemplo seguro para la tesis:

```properties
MP_MOCK=true
MP_OAUTH_MOCK=true
MP_SIMULATION_STATUS=pending
MP_SIMULATION_STATUS_DETAIL=pending_waiting_payment
MP_MARKETPLACE_FEE_PERCENT=10.00

PAYOUT_MOCK=true

MP_OAUTH_CLIENT_ID=
MP_OAUTH_REDIRECT_URL=http://localhost:8080/pagos/mercadopago/oauth/callback
MP_OAUTH_AUTHORIZATION_URL=https://auth.mercadopago.com/authorization
```

No deben versionarse:

```properties
MP_ACCESS_TOKEN
MP_CLIENT_SECRET
MP_REFRESH_TOKEN
JWT_SECRET
```

Los secretos productivos deben cargarse mediante GitHub Secrets o un gestor de
secretos equivalente.

## 10. Pruebas

Validación actual del backend:

```text
528 tests
0 fallos
0 errores
```

La cobertura incluye:

- Checkout.
- Idempotencia.
- Webhooks duplicados.
- Estados aprobados y rechazados.
- Contracargos.
- Reembolsos.
- Liquidaciones pendientes.
- Aprobación manual.
- Fallos del proveedor.
- Ledger financiero.
- Persistencia.
- Configuración por sucursal.

## 11. Activación de Mercado Pago real

La activación real no forma parte del alcance simulado actual. Para realizarla
posteriormente será necesario:

1. Crear una aplicación Marketplace en Mercado Pago.
2. Configurar OAuth real.
3. Implementar el intercambio seguro del `code` por tokens.
4. Guardar refresh tokens cifrados.
5. Configurar URLs HTTPS.
6. Usar los tokens de cada local al crear preferencias.
7. Validar webhooks productivos.
8. Realizar pruebas de conciliación.
9. Confirmar aspectos legales, fiscales y contractuales.

Nunca se deben pegar tokens en conversaciones, commits, issues ni archivos
versionados. Los tokens compartidos accidentalmente deben revocarse y regenerarse.

## 12. Estado del proyecto

La implementación cumple el 100 % del alcance funcional simulado para la tesis.
No debe interpretarse como autorización para procesar dinero real sin completar
la activación productiva descrita en la sección anterior.
