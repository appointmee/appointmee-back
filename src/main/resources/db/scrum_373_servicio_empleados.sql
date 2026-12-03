-- SCRUM-373: asignacion de empleados a servicios por sucursal
-- Crea la tabla intermedia servicio_empleados.
-- La asignacion es por servicio (y el servicio pertenece a una sucursal), por lo que
-- queda aislada por sucursal. No se migran asignaciones existentes: los empleados
-- actuales no quedan habilitados automaticamente para ningun servicio.

BEGIN;

CREATE TABLE IF NOT EXISTS servicio_empleados (
    servicio_id INTEGER NOT NULL,
    empleado_id INTEGER NOT NULL,
    CONSTRAINT pk_servicio_empleados PRIMARY KEY (servicio_id, empleado_id),
    CONSTRAINT fk_servicio_empleados_servicio
        FOREIGN KEY (servicio_id) REFERENCES servicios (id) ON DELETE CASCADE,
    CONSTRAINT fk_servicio_empleados_empleado
        FOREIGN KEY (empleado_id) REFERENCES usuarios (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_servicio_empleados_empleado_id
    ON servicio_empleados (empleado_id);

CREATE INDEX IF NOT EXISTS idx_servicio_empleados_servicio_id
    ON servicio_empleados (servicio_id);

COMMIT;
