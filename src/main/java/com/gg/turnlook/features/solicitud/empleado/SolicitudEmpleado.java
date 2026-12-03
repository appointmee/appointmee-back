package com.gg.turnlook.features.solicitud.empleado;

import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;







/**
 * Invitación de una sucursal a un usuario para trabajar como empleado.
 *
 * El usuario invitado es quien acepta o rechaza: al aceptar se le otorga el rol
 * EMPLEADO y se lo agrega a la sucursal. Estado y fecha se asignan al persistir.
 */
@Entity
@Table(name = "solicitudes_empleado")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SolicitudEmpleado {


    /** Identificador generado por la base de datos. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Estado de la invitación, inicializado en PENDIENTE al persistir. */
    @Enumerated(EnumType.STRING)
    private EstadoSolicitud estado;

    /** Fecha de envío de la invitación, asignada automáticamente. */
    @Column(name = "fecha_solicitud", nullable = false)
    private LocalDate fechaSolicitud;


    /** Usuario invitado, que decide si acepta o rechaza. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empleado_id")
    private Usuario empleado;


    /** Sucursal que envía la invitación y donde se vinculará al empleado. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sucursal_id")
    private Sucursal sucursal;



    /**
     * Fija el estado inicial y la fecha de envío antes de la primera inserción.
     */
    @PrePersist
    public void prePersist() {
        this.estado = EstadoSolicitud.PENDIENTE;
        this.fechaSolicitud = LocalDate.now();
    }



    /**
     * Crea la invitación con sus dos participantes.
     *
     * @param sucursal sucursal que envía la invitación
     * @param empleado usuario invitado a trabajar allí
     */
    public SolicitudEmpleado(Sucursal sucursal, Usuario empleado) {
        this.sucursal = sucursal;
        this.empleado = empleado;
    }


}





