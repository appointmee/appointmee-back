-- SCRUM-356 / US-PAGO-C04: soporte para firma, dedupe y outbox de webhooks.
-- Idempotente: se puede ejecutar más de una vez.

ALTER TABLE payment_webhook_events ADD COLUMN IF NOT EXISTS payment_id VARCHAR(100);

CREATE INDEX IF NOT EXISTS idx_webhook_event_pending
    ON payment_webhook_events (processed_at, attempts, received_at);
