-- SCRUM-391: habilita la modalidad de pago presencial por sucursal.
-- Ejecutar manualmente en Supabase (PostgreSQL) antes de desplegar el backend.

ALTER TABLE sucursales
    ADD COLUMN IF NOT EXISTS permite_pago_en_local BOOLEAN NOT NULL DEFAULT FALSE;

-- Las sucursales existentes quedan con pago presencial deshabilitado.
UPDATE sucursales
SET permite_pago_en_local = FALSE
WHERE permite_pago_en_local IS NULL;
