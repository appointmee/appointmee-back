package com.gg.turnlook.features.turno;

/**
 * Alcance del historial de empleados que se consulta en la agenda de una
 * sucursal.
 *
 * <p>La pertenencia se evalúa siempre contra la sucursal consultada y contra el
 * estado actual de la cuenta: {@link #ACTUALES} incluye a quienes hoy figuran
 * en {@code sucursal_empleados} y están activos; {@link #PASADOS} incluye a
 * quienes ya no tienen un vínculo vigente (desvinculados o con la cuenta dada
 * de baja), sin importar su estado global en otra sucursal.</p>
 */
public enum FiltroEmpleadosAgenda {
    ACTUALES,
    PASADOS
}
