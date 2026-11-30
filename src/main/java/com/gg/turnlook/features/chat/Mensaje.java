package com.gg.turnlook.features.chat;

import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Mensaje persistido de una conversación.
 * El estado de entrega arranca en ENVIADO y se actualiza con los ACK del destinatario.
 * El par (conversación, clienteMensajeId) es la clave de idempotencia que evita
 * duplicar un mensaje cuando el cliente reintenta el envío.
 */
@Entity
@Table(name = "mensajes",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_mensaje_conversacion_cliente_mensaje",
                columnNames = {"conversacion_id", "cliente_mensaje_id"}))
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Mensaje {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversacion_id", nullable = false)
    private Conversacion conversacion;

    /** Remitente; el servicio lo toma de la participación del usuario autenticado. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id", nullable = false)
    private Usuario autor;

    /** Texto ya recortado y validado en el servicio, con 2000 caracteres como máximo. */
    @Column(name = "contenido", nullable = false, length = 2000)
    private String contenido;

    /** Fecha de persistencia del mensaje; se completa automáticamente. */
    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    /**
     * Estado de entrega del mensaje. Arranca en ENVIADO y avanza con los ACK
     * del destinatario o con la consulta del historial.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_entrega", nullable = false, length = 20)
    private EstadoEntrega estadoEntrega = EstadoEntrega.ENVIADO;

    /** Identificador generado por el cliente: clave de idempotencia dentro del chat. */
    @Column(name = "cliente_mensaje_id", nullable = false)
    private UUID clienteMensajeId;

    /** Asegura fecha y estado iniciales aunque se construya la entidad sin ellos. */
    @PrePersist
    public void prePersist() {
        if (this.fechaCreacion == null) {
            this.fechaCreacion = LocalDateTime.now();
        }
        if (this.estadoEntrega == null) {
            this.estadoEntrega = EstadoEntrega.ENVIADO;
        }
    }
}
