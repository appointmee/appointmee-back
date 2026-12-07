-- SCRUM-389: revertir la arquitectura de pagos centralizados.
--
-- ADVERTENCIA IMPORTANTE (leer antes de ejecutar):
--   * Este script ELIMINA DEFINITIVAMENTE las tablas de pagos, liquidaciones,
--     ledger y webhooks creadas por el modelo de pagos centralizados. Se pierde
--     todo el historial de pagos, reembolsos, liquidaciones y auditoría asociado.
--   * No se debe ejecutar si todavía se necesita conservar ese historial para
--     auditoría, conciliación o soporte. En ese caso, exportar/archivar primero.
--   * No se ejecuta automáticamente desde la aplicación. Debe correrse a mano
--     en Supabase/PostgreSQL, con un backup previo y en una ventana controlada.
--   * El orden respeta las dependencias (primero las tablas hijas y al final
--     `pagos`) y evita `CASCADE` para no borrar objetos por accidente.
--   * Es idempotente: puede ejecutarse varias veces sin error.
--
-- Tablas afectadas (todas pertenecen al modelo nuevo):
--   financial_operations, payment_releases, payment_transactions,
--   payment_webhook_events, payment_configurations, payout_operations, pagos.
--
-- Tablas que NO se tocan (negocio actual): turnos, sucursales, usuarios,
-- servicios, notificaciones, etc. El pago vuelve a resolverse con el link de
-- Mercado Pago y el estado del propio turno.

BEGIN;

-- 1) Auditoría/ledger: depende de pagos.
DROP TABLE IF EXISTS financial_operations;

-- 2) Reembolsos y liberaciones: dependen de pagos y turnos.
DROP TABLE IF EXISTS payment_releases;

-- 3) Transacciones del proveedor: dependen de pagos.
DROP TABLE IF EXISTS payment_transactions;

-- 4) Eventos de webhook: no depende de otras tablas del modelo.
DROP TABLE IF EXISTS payment_webhook_events;

-- 5) Configuración de cobro por sucursal: no depende de pagos.
DROP TABLE IF EXISTS payment_configurations;

-- 6) Órdenes de payout/liquidación: dependen de sucursales.
DROP TABLE IF EXISTS payout_operations;

-- 7) Tabla raíz del modelo: depende de turnos y sucursales.
--    Se elimina al final, cuando ya no quedan tablas hijas que la referencien.
DROP TABLE IF EXISTS pagos;

COMMIT;

-- Verificación posterior sugerida (no modifica datos):
--   SELECT table_name
--     FROM information_schema.tables
--    WHERE table_schema = 'public'
--      AND table_name IN ('pagos', 'payment_transactions', 'payment_webhook_events',
--                         'payment_releases', 'financial_operations',
--                         'payment_configurations', 'payout_operations');
-- Debe devolver 0 filas.
