-- SCRUM-374: dias laborables de cada empleado dentro de una sucursal.
-- Crea una fila por (sucursal, empleado) con el conjunto de dias en los que
-- puede atender. No se migran ni modifican turnos existentes: al no insertar
-- filas para los empleados actuales, todos arrancan sin dias laborables,
-- igual que los empleados nuevos.

BEGIN;

CREATE TABLE IF NOT EXISTS public.empleado_dias_laborables (
    sucursal_id INTEGER NOT NULL,
    empleado_id INTEGER NOT NULL,
    dias_laborables VARCHAR(120),
    CONSTRAINT pk_empleado_dias_laborables PRIMARY KEY (sucursal_id, empleado_id),
    CONSTRAINT fk_empleado_dias_laborables_sucursal
        FOREIGN KEY (sucursal_id) REFERENCES public.sucursales (id) ON DELETE CASCADE,
    CONSTRAINT fk_empleado_dias_laborables_empleado
        FOREIGN KEY (empleado_id) REFERENCES public.usuarios (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_empleado_dias_laborables_empleado_id
    ON public.empleado_dias_laborables (empleado_id);

COMMIT;
