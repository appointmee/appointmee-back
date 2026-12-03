package com.gg.turnlook.features.sucursal.diaslaborables;

import com.gg.turnlook.common.util.DiasSemanaConverter;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.util.HashSet;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Días en los que un empleado puede atender en una sucursal concreta. Se
 * reutiliza el conversor de los días de apertura: el conjunto se guarda ordenado
 * como texto en una sola columna, sin una fila por día. Un conjunto vacío
 * significa que el empleado no trabaja ningún día en esa sucursal.
 */
@Entity
@Table(name = "empleado_dias_laborables")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoDiasLaborables {

    /** Par {@code (sucursal_id, empleado_id)} que identifica la configuración. */
    @EmbeddedId
    @AttributeOverrides({
            @AttributeOverride(name = "sucursalId", column = @Column(name = "sucursal_id")),
            @AttributeOverride(name = "empleadoId", column = @Column(name = "empleado_id"))
    })
    private EmpleadoDiasLaborablesId id;

    /** Días laborables convertidos a nombres; nunca null en una entidad nueva. */
    @Convert(converter = DiasSemanaConverter.class)
    @Column(name = "dias_laborables", length = 120)
    private Set<DayOfWeek> dias = new HashSet<>();
}
