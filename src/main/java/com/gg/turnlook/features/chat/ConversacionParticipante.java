package com.gg.turnlook.features.chat;

import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Participante autorizado de una conversación: quien solicita el turno o quien
 * lo desarrolla. El rol se deriva del turno al responder, no se persiste.
 * La restricción única garantiza una sola fila por usuario en cada conversación.
 */
@Entity
@Table(name = "conversacion_participantes",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_participante_conversacion_usuario",
                columnNames = {"conversacion_id", "usuario_id"}))
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ConversacionParticipante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversacion_id", nullable = false)
    private Conversacion conversacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    /** Momento en que el usuario quedó habilitado para usar la conversación. */
    @Column(name = "fecha_alta", nullable = false)
    private LocalDateTime fechaAlta;

    /**
     * Último mensaje que el participante marcó como leído. Es una marca individual:
     * los mensajes posteriores cuentan como no leídos para este usuario aunque el
     * otro participante ya haya leído el hilo.
     */
    @Column(name = "ultimo_mensaje_leido_id")
    private Long ultimoMensajeLeidoId;

    /** Completa la fecha de alta cuando el llamador no la proveyó. */
    @PrePersist
    public void prePersist() {
        if (this.fechaAlta == null) {
            this.fechaAlta = LocalDateTime.now();
        }
    }
}
