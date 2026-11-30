package com.gg.turnlook.features.sucursal.cierresexcepcionales;

import com.gg.turnlook.features.sucursal.Sucursal;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Fecha puntual en la que una sucursal no atiende, con independencia de sus
 * días habituales de apertura y de los días laborables de sus empleados. Este
 * cierre prevalece sobre ambos: la disponibilidad lo consulta como última regla.
 * La restricción única evita dos filas para la misma sucursal y fecha.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(
        name = "sucursal_cierres_excepcionales",
        uniqueConstraints = @UniqueConstraint(
                name = "ux_sucursal_cierres_excepcionales_sucursal_fecha",
                columnNames = {"sucursal_id", "fecha"}))
public class SucursalCierreExcepcional {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Sucursal cerrada; la mitad de la clave natural junto con la fecha. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sucursal_id", nullable = false)
    private Sucursal sucursal;

    /** Día completo sin atención; no incluye hora porque bloquea la jornada entera. */
    @Column(name = "fecha", nullable = false)
    private LocalDate fecha;

    /**
     * Crea un cierre para una fecha y sucursal ya resueltas.
     *
     * @param sucursal sucursal que no atiende
     * @param fecha fecha del cierre
     */
    public SucursalCierreExcepcional(Sucursal sucursal, LocalDate fecha) {
        this.sucursal = sucursal;
        this.fecha = fecha;
    }
}
