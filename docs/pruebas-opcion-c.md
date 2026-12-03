# Cobertura de pruebas · Opción C (SCRUM-352 / US-PAGO-C10)

Mapeo de cada caso del enunciado a un test ejecutable. Se usa
**`PaymentGateway`** (nombre real del puerto; el enunciado lo llama `MercadoPagoGateway`)
y **`PayoutProvider`** mockeados.

> El enunciado habla de **14 casos** pero enumera **12**. No existe documentación adicional
> en los repositorios (Jira, ADRs ni `docs/`) que identifique los dos faltantes; por pedido
> expreso se omiten y no se inventan. Los 12 listados están cubiertos abajo.

| # | Caso | Test de referencia | Tipo | Estado |
|---|---|---|---|---|
| 1 | Pago aprobado | `MercadoPagoServiceTest.pagoAprobadoConfirmaElTurno` | servicio, `PaymentGateway` mockeado | ✅ |
| 2 | Pago rechazado | `MercadoPagoServiceTest.pagoRechazadoMarcaElTurno` | servicio, `PaymentGateway` mockeado | ✅ |
| 3 | Abandono de checkout | `CheckoutAbandonadoTest.checkoutAbandonadoNoConfirmaNiRechazaElTurno` y `webhookDeCheckoutAbandonadoNoModificaElTurno` | servicio, gateway mockeado | ✅ (adjunto) |
| 4 | Webhook duplicado | `PagosCentralizadosPersistenciaTest.deduplicaEventosDeWebhookPorProveedorYEventId` | `@DataJpaTest`, H2 | ✅ (persistencia) |
| 5 | Turno cancelado | `GestionFinancieraCasosTest.turnoCanceladoNoGeneraMovimientosFinancieros` | servicio, `PayoutProvider` mockeado | ✅ |
| 6 | No asistencia | `GestionFinancieraCasosTest.noAsistenciaGeneraReembolsoConMotivo` | servicio, `PayoutProvider` mockeado | ✅ (adjunto) |
| 7 | Error de liberación | `GestionFinancieraCasosTest.errorDeLiberacionNoRegistraOrdenNiAsiento` | servicio, proveedor que lanza | ✅ (adjunto) |
| 8 | Contracargo (simulado) | `ContracargoWebhookTest.contracargoNoConfirmaNiRechazaElTurno` + `MercadoPagoSandboxAdapterTest.mapeaEstadosDelProveedorDeFormaExplicita` | servicio + adaptador | ✅ |
| 9 | Desvinculación | `GestionFinancieraCasosTest.desvinculacionImpideLiquidar` + `TurnoBajaServiceTest.laCancelacionNoGeneraMovimientosFinancieros` | servicio, `PayoutProvider` mockeado | ✅ (adjunto) |
| 10 | Reembolso | `PagoApiServiceTest.reembolsarParcialCambiaEstadoYCuentaEnLedger`, `PagoControllerTest.reembolsaParcialmente`, `MockPayoutAdapterTest.reembolsaUnaOrdenPersistidaYRespetaIdempotencia` | servicio + controller + adaptador | ✅ |
| 11 | Modificación posterior | `PagosCentralizadosPersistenciaTest.cambiarEstadoRegistraAsientoAppendOnlyYEncadenaElHash` + `InconsistenciaApiWebhookTest.webhookAtrasadoNoModificaUnEstadoFinal` | persistencia + servicio | ✅ (adjunto) |
| 12 | Inconsistencia API/webhook | `InconsistenciaApiWebhookTest.apiRechazadaNoConfirmaElTurnoAunqueElWebhookDigaAprobado` y `pagoAprobadoNoRevierteUnTurnoCancelado` | servicio, gateway mockeado | ✅ |

También hay cobertura HTTP del checkout en
`MercadoPagoControllerTest.endpointDeInicioDePagoEntregaElLinkAlCliente`, y de consulta,
liquidación y reembolso en `PagoControllerTest`.

## Gaps de producto detectados (fuera del alcance de esta historia de tests)

Estos casos no pueden probarse como escenarios completos porque el código productivo
correspondiente pertenece a historias aún pendientes (SCRUM-356, SCRUM-357 y SCRUM-358):

- **Abandono de checkout**: no hay evento ni entidad `Pago` creada en el contrato heredado;
  el cobro queda `CREATED` y el turno vence por plazo (10/20 minutos).
- **Webhook duplicado**: la deduplicación existe sólo como constraint única en
  `payment_webhook_events`; `MercadoPagoController.webhook` no persiste eventos ni valida firma.
- **Consulta de liquidación en el front**: se cubre con la vista mínima `/liquidaciones` del
  PR de `appointmee-front` (estados separados); la gestión completa de pagos sigue en SCRUM-357.
- **No asistencia**: no existe estado de inasistencia; el motivo aparece sólo como texto libre
  en un reembolso.
- **Error de liberación**: `PagoApiService.liquidar` no inspecciona `PayoutResult.status()`;
  un payout `FAILED` hoy marca igualmente el pago como `RELEASED`. Sí se cubre el caso en que
  el proveedor lanza excepción.
- **Contracargo**: se traduce el estado y no se toca el turno, pero no se escribe asiento
  `CHARGED_BACK` en el ledger (`FinancialOperationType.CHARGED_BACK` sin uso).
- **Desvinculación**: cancela turnos, pero no desvincula ni reembolsa pagos; `Pago.turno` no es nulo.
- **Modificación posterior**: el ledger es append-only con hash-chain, pero no hay método de
  verificación de la cadena; `Pago` sí es mutable.
- **Inconsistencia API/webhook**: no hay servicio que compare el payload del webhook contra la
  API; la API siempre se consulta y prevalece.

## Liquidación automática y reembolsos (SCRUM-358 / US-PAGO-C06)

La liquidación ya no depende de que el empleador llame a `POST /pagos/{id}/payout`:
`TurnoService` publica `TurnoRealizadoEvent` al finalizar el turno y
`TurnoBajaService`/`TurnoService` publican `TurnoCanceladoEvent` al cancelarlo.
`LiquidacionTurnoListener` se suscribe después del commit y delega en
`PagoApiService`:

- Turno `REALIZADO` con pago `CAPTURED`: crea una `PaymentRelease` en
  `RELEASE_PENDING` (`ReleaseStatus.PENDING` + `SettlementState.RELEASE_PENDING`),
  llama a `PayoutProvider.pay` con clave `payout-<pagoId>` y asienta `RELEASED`.
- Turno `CANCELADO` antes de realizarse: cancela las órdenes pendientes, **no llama
  a `pay`**, pasa a `REFUND_PENDING` y simula el reembolso.
- Pago rechazado: por un `PayoutResult.FAILED` la orden fallida pasa a
  `REFUND_PENDING`; por un rechazo de la pasarela (`TurnoService.setearPagoRechazado`,
  origen del webhook `FAILED`) se publica `PagoRechazadoEvent` y también se simula
  el reembolso.
- Reembolsos parciales y totales: cada uno genera una `PaymentRelease` con
  `status = REFUNDED`, importe y motivo, además de los asientos del ledger. Se
  consultan con `GET /pagos/{id}/reembolsos`.

Tests: `LiquidacionPorTurnoTest` (criterios de aceptación) y
`LiquidacionEventosTest` (publicación y suscripción a los eventos). El único
cambio de esquema es un índice en `payment_releases`; la constraint única ya
existía en `pagos_centralizados.sql`.

## Comandos

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw -Dtest=LiquidacionPorTurnoTest,\
LiquidacionEventosTest test

JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw -Dtest=ContracargoWebhookTest,\
InconsistenciaApiWebhookTest,CheckoutAbandonadoTest,GestionFinancieraCasosTest,\
PagoApiServiceTest,PagoControllerTest,MercadoPagoServiceTest,MercadoPagoControllerTest,\
PagosCentralizadosPersistenciaTest,MockPayoutAdapterTest test
```
