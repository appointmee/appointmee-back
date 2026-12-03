CREATE TABLE IF NOT EXISTS realtime_outbox (
    id              BIGSERIAL PRIMARY KEY,
    recipient       VARCHAR(320) NOT NULL,
    destination     VARCHAR(120) NOT NULL,
    payload         TEXT NOT NULL,
    attempts        INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP NOT NULL DEFAULT now(),
    published_at    TIMESTAMP,
    last_error      VARCHAR(500),
    created_at      TIMESTAMP NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_realtime_outbox_pending
    ON realtime_outbox (published_at, next_attempt_at, id);
