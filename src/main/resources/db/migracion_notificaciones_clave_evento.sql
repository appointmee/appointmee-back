-- Migracion manual (Supabase/PostgreSQL) para refactor de notificaciones (3 categorias).
-- Ejecutar manualmente. No elimina datos existentes.
-- Requisito: la app usa spring.jpa.hibernate.ddl-auto=validate y el modelo espera clave_evento.

BEGIN;

-- 1) Nuevo tipo de destino (idempotente para Postgres enums manejados como check/constraint por JPA se omite;
--    si destino_tipo/tipo son VARCHAR, no requiere cambio de enum DB).
-- 2) Columna para dedupe idempotente por evento/recurso/destinatario.
ALTER TABLE notificaciones
    ADD COLUMN IF NOT EXISTS clave_evento VARCHAR(180);

-- 3) Indice unico parcial: evita duplicados solo cuando hay clave_evento.
CREATE UNIQUE INDEX IF NOT EXISTS uq_notificaciones_clave_evento_usuario
    ON notificaciones (clave_evento, usuario_id)
    WHERE clave_evento IS NOT NULL;

COMMIT;

-- Verificacion sugerida:
-- SELECT column_name, data_type, is_nullable
-- FROM information_schema.columns
-- WHERE table_name = 'notificaciones' AND column_name = 'clave_evento';
-- SELECT indexname, indexdef FROM pg_indexes WHERE tablename = 'notificaciones';
