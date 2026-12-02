-- SCRUM-358: liquidación automática por evento de turno y auditoría de reembolsos.
-- El esquema de pagos centralizados ya contiene payment_releases con su constraint
-- única uk_payment_release_idempotency, que impide dos liberaciones del mismo pago.
-- Las órdenes de reembolso (parcial o total) se registran en esa misma tabla con
-- status = 'REFUNDED' (VARCHAR(30): no requiere alterar el tipo de columna).

-- Índice para el historial de reembolsos por pago consultado en GET /pagos/{id}/reembolsos.
CREATE INDEX IF NOT EXISTS idx_payment_release_pago_status
    ON payment_releases (pago_id, status, id);
