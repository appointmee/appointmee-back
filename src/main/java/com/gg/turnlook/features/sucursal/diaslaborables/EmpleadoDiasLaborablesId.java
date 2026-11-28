package com.gg.turnlook.features.sucursal.diaslaborables;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/// La configuracion es por empleado **dentro de una sucursal**: un mismo
/// usuario puede trabajar dias distintos en sucursales distintas.

@Embeddable
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoDiasLaborablesId implements Serializable {

    @Column(name = "sucursal_id", nullable = false)
    private Integer sucursalId;

    @Column(name = "empleado_id", nullable = false)
    private Integer empleadoId;
}
