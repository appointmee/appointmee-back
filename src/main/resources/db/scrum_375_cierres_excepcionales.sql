-- SCRUM-375: fechas puntuales de cierre excepcional de cada sucursal.
-- Ejecutar manualmente en PostgreSQL antes de arrancar la aplicación:
-- ddl-auto=validate no crea ni modifica esta tabla.
-- No elimina ni modifica datos existentes.

BEGIN;

CREATE TABLE IF NOT EXISTS public.sucursal_cierres_excepcionales (
    id          SERIAL      NOT NULL,
    sucursal_id INTEGER     NOT NULL,
    fecha       DATE        NOT NULL,
    CONSTRAINT pk_sucursal_cierres_excepcionales PRIMARY KEY (id),
    CONSTRAINT ux_sucursal_cierres_excepcionales_sucursal_fecha
        UNIQUE (sucursal_id, fecha),
    CONSTRAINT fk_sucursal_cierres_excepcionales_sucursal
        FOREIGN KEY (sucursal_id) REFERENCES public.sucursales (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_sucursal_cierres_excepcionales_sucursal_fecha
    ON public.sucursal_cierres_excepcionales (sucursal_id, fecha);

COMMIT;
