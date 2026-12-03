package com.gg.turnlook.features.chat;

import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Conversación entre el cliente y el empleado que lo atiende.
 * El empleado puede ser el empleador de la sucursal. Puede estar asociada
 * a un turno o existir de forma independiente.
 *
 * <p>Los usuarios habilitados se registran como {@link ConversacionParticipante};
 * {@code ultimoMensajeId} es un puntero desnormalizado al último mensaje persistido
 * y sirve de cota superior para contar los no leídos de cada participante.</p>
 */
@Entity
@Table(name = "conversaciones")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Conversacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sucursal_id", nullable = false)
    private Sucursal sucursal;

    /** Turno del que nació el chat; nulo si la conversación es independiente. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "turno_id")
    private Turno turno;

    /** Cliente solicitante, también registrado como participante del chat. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Usuario cliente;

    /** Alta de la conversación; se completa automáticamente antes de persistir. */
    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    /**
     * Id del último mensaje persistido; no es una foreign key y se actualiza en cada envío.
     * Se mantiene para ordenar listados sin subconsultas y como cota de lectura.
     */
    @Column(name = "ultimo_mensaje_id")
    private Long ultimoMensajeId;

    /** Completa la fecha de creación cuando el llamador no la proveyó. */
    @PrePersist
    public void prePersist() {
        if (this.fechaCreacion == null) {
            this.fechaCreacion = LocalDateTime.now();
        }
    }
}
