package com.gg.turnlook.features.notificacion;

import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Notificación in-app asociada a un usuario.
 *
 * <p>La fecha se genera al persistir y el estado de lectura arranca en {@code false}.
 * La entidad no se expone directamente: el servicio la convierte en DTO.</p>
 */
@Entity
@Table(name = "notificaciones")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Notificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Destinatario de la notificación; se excluye de toString/equals para no recorrer su grafo. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 30)
    private TipoNotificacion tipo;

    @Column(name = "titulo", nullable = false, length = 120)
    private String titulo;

    @Column(name = "mensaje", nullable = false, length = 500)
    private String mensaje;

    /** Momento de creación; se fija automáticamente antes de persistir. */
    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    /** Estado de lectura in-app, independiente de la marca de lectura del chat. */
    @Column(name = "leida", nullable = false)
    private boolean leida;

    /** Entidad concreta a abrir; opcional para notificaciones sin destino navegable. */
    @Enumerated(EnumType.STRING)
    @Column(name = "destino_tipo", length = 30)
    private TipoDestinoNotificacion destinoTipo;
    
    /** Id de la entidad indicada por {@code destinoTipo}; nulo si no hay destino navegable. */
    @Column(name = "destino_id")
    private Integer destinoId;

    /** Sucursal asociada al destino, necesaria para las rutas de turnos y pagos. */
    @Column(name = "sucursal_id")
    private Integer sucursalId;

    /** Fija la fecha de creación al persistir, salvo que ya venga definida. */
    @PrePersist
    void asignarFechaCreacion() {
        if (fechaCreacion == null) {
            fechaCreacion = LocalDateTime.now();
        }
    }
}
