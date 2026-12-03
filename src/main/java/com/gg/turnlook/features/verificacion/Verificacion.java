package com.gg.turnlook.features.verificacion;

import com.gg.turnlook.features.verificacion.enums.CanalVerificacion;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Solicitud de código de verificación. Cubre tanto los códigos genéricos por
 * destinatario (email o WhatsApp) como los vinculados a una cuenta: activación
 * de email y cambio de correo. Solo se persiste el hash del código.
 */
@Entity
@Table(name="verificacion")
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Setter

public class Verificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Null en códigos genéricos; los códigos de cuenta se vinculan a su usuario.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    @com.fasterxml.jackson.annotation.JsonIgnore
    private com.gg.turnlook.features.usuario.Usuario usuario;

    @Enumerated(EnumType.STRING)
    /** Medio por el que se envió el código. */
    @Column(nullable=false)
    private CanalVerificacion canal;

    /** Email o teléfono; en el cambio de correo lleva el prefijo del flujo. */
    @Column(nullable=false)
    private String destinatario;

    /** Hash del código de seis dígitos; el código en claro nunca se guarda. */
    @Column(nullable=false)
    private String codigoHash;

    /** Momento de emisión, usado para el tiempo de espera entre envíos. */
    @Column(nullable=false)
    private Instant fechaCreacion;

    /** Momento a partir del cual el código deja de ser válido (5 minutos). */
    @Column(nullable=false)
    private Instant fechaVencimiento;

    /** null mientras el código sigue vigente; se completa al usarlo o invalidarlo. */
    private Instant fechaUso;

    /** Fallos de confirmación acumulados; a partir de 5 el código se agota. */
    @Column(nullable = false)
    private Integer intentosFallidos;

}
