package com.gg.turnlook.features.solicitud.empleador;

import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;






/**
 * Solicitud enviada por un usuario para obtener el rol de empleador.
 *
 * El estado y la fecha se fijan al persistir ({@link #prePersist()}); la
 * aprobación o el rechazo los cambia después el servicio. Las ubicaciones son
 * propuestas informativas para el administrador: no crean sucursales.
 */
@Entity
@Table(name = "solicitudes_empleador")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SolicitudEmpleador {


    /** Identificador generado por la base de datos. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Justificación del solicitante; entre 20 y 3000 caracteres. */
    @Column(nullable = false, length = 3000)
    private String motivo;

    /** Estado de la solicitud, inicializado en PENDIENTE al persistir. */
    @Enumerated(EnumType.STRING)
    private EstadoSolicitud estado;

    /** Fecha de envío, asignada automáticamente al persistir. */
    @Column(name = "fecha_solicitud", nullable = false)
    private LocalDate fechaSolicitud;


    /** Usuario autenticado que pide el rol, resuelto por email en el servicio. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /**
     * Ubicaciones propuestas en la solicitud. Se persisten en cascada y se
     * muestran en el detalle; no se usan para dar de alta sucursales.
     */
    @OneToMany(mappedBy = "solicitud", cascade = CascadeType.ALL,
            orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<UbicacionSolicitud> ubicaciones = new ArrayList<>();



    /**
     * Fija el estado inicial y la fecha de envío antes de la primera inserción.
     */
    @PrePersist
    public void prePersist() {

        this.estado = EstadoSolicitud.PENDIENTE;
        this.fechaSolicitud = LocalDate.now();
    }



    /**
     * Crea la solicitud con el motivo y el solicitante.
     *
     * @param motivo justificación ya validada y recortada por el servicio
     * @param usuario usuario que solicita el rol
     */
    public SolicitudEmpleador(String motivo, Usuario usuario) {
        this.motivo = motivo;
        this.usuario = usuario;
    }


    /**
     * Agrega una ubicación manteniendo ambos lados de la relación para que
     * Hibernate persista el vínculo con la solicitud.
     *
     * @param ubicacion ubicación propuesta, todavía sin solicitud asignada
     */
    public void agregarUbicacion(UbicacionSolicitud ubicacion) {
        if (this.ubicaciones == null) {
            this.ubicaciones = new ArrayList<>();
        }
        this.ubicaciones.add(ubicacion);
        ubicacion.setSolicitud(this);
    }



}





