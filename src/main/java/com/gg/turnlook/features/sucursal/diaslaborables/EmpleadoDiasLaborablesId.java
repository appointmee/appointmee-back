package com.gg.turnlook.features.sucursal.diaslaborables;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Clave compuesta de la configuración de días laborables. La configuración es
 * por empleado dentro de una sucursal: un mismo usuario puede trabajar días
 * distintos en sucursales distintas. Implementa {@link Serializable} porque JPA
 * la usa como {@code @EmbeddedId}.
 */
@Embeddable
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoDiasLaborablesId implements Serializable {

    /** Sucursal a la que pertenece la configuración. */
    @Column(name = "sucursal_id", nullable = false)
    private Integer sucursalId;

    /** Empleado configurado dentro de esa sucursal. */
    @Column(name = "empleado_id", nullable = false)
    private Integer empleadoId;
}
