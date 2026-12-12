-- Notificaciones in-app (modelo simplificado: TURNOS / SOLICITUDES / RESENAS).
-- El esquema se aplica a mano: spring.jpa.hibernate.ddl-auto=validate.

CREATE TABLE IF NOT EXISTS notificaciones (
    id             SERIAL      PRIMARY KEY,
    usuario_id     INTEGER     NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    tipo           VARCHAR(30) NOT NULL,
    titulo         VARCHAR(120) NOT NULL,
    mensaje        VARCHAR(500) NOT NULL,
    fecha_creacion TIMESTAMP   NOT NULL DEFAULT now(),
    leida          BOOLEAN     NOT NULL DEFAULT FALSE,
    destino_tipo   VARCHAR(30),
    destino_id     INTEGER,
    sucursal_id    INTEGER,
    clave_evento   VARCHAR(120)
);

CREATE INDEX IF NOT EXISTS idx_notificaciones_usuario_fecha
    ON notificaciones (usuario_id, fecha_creacion DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_notificaciones_usuario_leida
    ON notificaciones (usuario_id, leida);

-- Evita duplicados por destinatario+evento (webhooks/reintentos). Permite NULL para casos sin clave.
CREATE UNIQUE INDEX IF NOT EXISTS uq_notificaciones_usuario_clave_evento
    ON notificaciones (usuario_id, clave_evento)
    WHERE clave_evento IS NOT NULL;
