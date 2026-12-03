# Integración de pagos sandbox

> Para la documentación consolidada de arquitectura, OAuth, checkout, estados,
> liquidaciones, políticas, configuración y pruebas, consultar
> [`pagos-integracion-completa.md`](./pagos-integracion-completa.md).

## Alcance actual

AppointMee cobra en Mercado Pago sandbox y registra el pago asociado al turno. Cada
sucursal tiene una configuración independiente en `payment_configurations`, con un
`account_reference` lógico. En sandbox, si la sucursal todavía no tiene configuración,
se crea automáticamente como `sandbox-sucursal-<id>`.

No se usan credenciales productivas ni se mueve dinero real. El proveedor simulado en
memoria está activo por defecto:

```properties
app.pagos.mercadopago.mock=true
app.pagos.mercadopago.simulation.status=pending
```

Para probar un pago aprobado o rechazado se puede cambiar `status` a `approved` o
`rejected` y ajustar `status-detail`. La implementación REST real solo se habilita
explícitamente con `app.pagos.mercadopago.mock=false`.

## Flujo

1. El cliente solicita `POST /pagos/{turnoId}`.
2. Se crea o reutiliza el pago centralizado con la clave `pago-turno-<turnoId>`.
3. El adaptador de Mercado Pago crea la preferencia con `X-Idempotency-Key` y metadatos
   de la sucursal.
4. El webhook valida firma, deduplica por proveedor/evento y procesa mediante outbox.
5. Un pago aprobado pasa a `CAPTURED/HELD_POLICY`; uno rechazado pasa a `FAILED/NOT_DUE`.
6. Cada sucursal puede iniciar su vinculación en
   `GET /pagos/mercadopago/oauth/{sucursalId}/authorize`.
7. El callback valida `state` de un solo uso y completa la cuenta sandbox simulada.
8. Al realizarse el turno, se prepara una orden `RELEASE_PENDING`.
9. Un empleador o administrador debe aprobarla mediante `POST /pagos/{id}/payout`.
10. Solo una respuesta `PAID` permite pasar a `RELEASED`.

## Extensión de liquidaciones

La lógica de negocio depende únicamente de `com.gg.turnlook.features.payment.PayoutProvider`.
La implementación activa por defecto es `MockPayoutAdapter`, controlada por:

```properties
app.pagos.payout.mock=true
```

Para incorporar otro método, se debe implementar `PayoutProvider`, conservar las claves de
idempotencia y seleccionar el adaptador desde configuración. El mock permanece disponible
para pruebas y desarrollo.

## Reglas de negocio configuradas

- Moneda: ARS.
- Comisión del marketplace: 10 % (`marketplace_fee` en la integración real).
- No hay reembolsos parciales: un reembolso aprobado devuelve el importe completo.
- Cancelación del cliente: permitida hasta 3 horas antes del turno.
- Inasistencia: sin reembolso.
- La aprobación manual es obligatoria para toda liquidación.
