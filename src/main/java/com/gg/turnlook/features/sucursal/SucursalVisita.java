package com.gg.turnlook.features.sucursal;

import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Última visita de un usuario a una sucursal. La restricción única por par
 * usuario/sucursal permite tratar cada fila como registro vigente y que una
 * visita posterior solo actualice su fecha, sin acumular historial.
 */
@Entity
@Table(name = "sucursales_vistas", uniqueConstraints = @UniqueConstraint(
        name = "ux_sucursales_vistas_usuario_sucursal",
        columnNames = {"usuario_id", "sucursal_id"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SucursalVisita {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Usuario que visitó la sucursal; mitad de la clave única de la tabla. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    /** Sucursal visitada; la otra mitad de la clave única de la tabla. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sucursal_id", nullable = false)
    private Sucursal sucursal;

    /** Momento de la visita más reciente; ordena la sección "visto recientemente". */
    @Column(name = "fecha_visita", nullable = false)
    private LocalDateTime fechaVisita;

    /**
     * Completa la fecha al insertar si el servicio no la proporcionó. Las
     * actualizaciones conservan la fecha que el servicio ya estableció.
     */
    @PrePersist
    public void prePersist() {
        if (this.fechaVisita == null) {
            this.fechaVisita = LocalDateTime.now();
        }
    }

}
