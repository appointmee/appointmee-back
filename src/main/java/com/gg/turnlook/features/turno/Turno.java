package com.gg.turnlook.features.turno;

import com.gg.turnlook.features.resenia.Resenia;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;









/**
 * Reserva de un servicio con un empleado asignado en una fecha y hora concretas.
 *
 * <p>Guarda el inicio del turno y dos marcas temporales independientes: la de creación
 * de la reserva, que no cambia, y la del último cambio de estado. El estado se persiste
 * como texto y las relaciones se cargan de forma diferida; los listados que necesitan
 * datos del cliente, empleado o sucursal declaran explícitamente su {@code EntityGraph}.</p>
 */
@Entity
@Table(name = "turnos")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Turno {



    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Inicio del turno; el fin se obtiene sumando la duración del servicio. */
    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    /** Momento de creación de la reserva: base del plazo de pago y del desempate de agendas. */
    @Column(name = "fecha_reserva", nullable = false)
    private LocalDateTime fechaReserva;

    /** Última transición de estado; null mientras el turno no sale de PENDIENTE. */
    @Column(name = "fecha_modificacion_estado")
    private LocalDateTime fechaModificacionEstado;

    /** Estado actual; las consultas de vencimiento usan la fecha de cambio o, si falta, fechaReserva. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoTurno estado = EstadoTurno.PENDIENTE;


    /** Cliente que reservó; determina la propiedad del turno en los endpoints propios. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    private Usuario cliente;


    /** Empleado asignado; la baja lógica de empleado alcanza sus turnos cancelables. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empleado_id")
    private Usuario empleado;


    /** Servicio reservado: de él salen la duración, el precio y la sucursal del turno. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "servicio_id")
    private Servicio servicio;


    /** Reseña del cliente, presente solo en turnos REALIZADO; la relación la posee Resenia. */
    @OneToOne(mappedBy = "turno")
    private Resenia resenia;




    /**
     * Completa {@code fechaReserva} con la hora actual solo si no fue informada,
     * de modo que el plazo de pago tenga siempre un punto de partida.
     */
    @PrePersist
    public void prePersist() {
        if (this.fechaReserva == null) {
            this.fechaReserva = LocalDateTime.now();
        }
    }




    /**
     * Crea un turno en estado PENDIENTE; {@code fechaReserva} se completa al persistir.
     *
     * @param fechaHora inicio del turno
     * @param cliente   cliente que reserva
     * @param empleado  empleado asignado
     * @param servicio  servicio reservado
     */
    public Turno(LocalDateTime fechaHora, Usuario cliente, Usuario empleado, Servicio servicio) {
        this.fechaHora = fechaHora;
        this.cliente = cliente;
        this.empleado = empleado;
        this.servicio = servicio;
    }


}



