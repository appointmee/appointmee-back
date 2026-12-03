package com.gg.turnlook.auth.password;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
/**
 * Token persistido para el flujo de recuperación de contraseña.
 * Se almacena solo el hash del token; el valor original se envía por email y nunca se guarda en claro.
 */
@Entity
@Table(name = "password_reset_tokens")
@Getter @Setter
public class PasswordResetToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Usuario dueño del token; se carga LAZY porque solo se usa al validar/restablecer. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;
    /** Hash SHA-256 del token enviado al cliente. */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;
    /** Instante de vencimiento absoluto del token. */
    @Column(name = "fecha_vencimiento", nullable = false)
    private Instant fechaVencimiento;
    /** Instante de uso; permite detectar tokens ya consumidos cuando se persiste. */
    @Column(name = "fecha_uso") private Instant fechaUso;
}
