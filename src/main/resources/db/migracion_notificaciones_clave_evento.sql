-- Migracion manual (Supabase/PostgreSQL) para refactor de notificaciones (3 categorias).
-- Ejecutar manualmente sobre la MISMA base de datos que usa la app.
-- No elimina datos existentes.
-- Requisito: la app usa spring.jpa.hibernate.ddl-auto=validate y la entidad espera clave_evento VARCHAR(120).

BEGIN;

ALTER TABLE notificaciones
    ADD COLUMN IF NOT EXISTS clave_evento VARCHAR(120);

-- Indice unico parcial: evita duplicados por destinatario+evento (webhooks/reintentos).
-- Permite NULL para notificaciones sin clave.
CREATE UNIQUE INDEX IF NOT EXISTS uq_notificaciones_usuario_clave_evento
    ON notificaciones (usuario_id, clave_evento)
    WHERE clave_evento IS NOT NULL;

COMMIT;

-- Verificacion sugerida (ejecutar despues):
-- SELECT column_name, data_type, character_maximum_length, is_nullable
-- FROM information_schema.columns
-- WHERE table_name = 'notificaciones' AND column_name = 'clave_evento';
--
-- SELECT indexname, indexdef
-- FROM pg_indexes
-- WHERE tablename = 'notificaciones'
--   AND indexname = 'uq_notificaciones_usuario_clave_evento';
--
-- Prueba funcional minima:
-- 1) Confirmar un turno pendiente (pago/local/webhook) => debe crear filas TURNOS para cliente/empleado/empleador.
-- 2) Repetir el mismo webhook/evento => no debe duplicar filas (misma clave_evento + usuario).
-- 3) Publicar resena de turno REALIZADO => crea filas RESENAS para empleado y empleador (no cliente).
-- 4) Enviar/aprobar/rechazar solicitud de empleador => crea fila SOLICITUDES para el solicitante.
