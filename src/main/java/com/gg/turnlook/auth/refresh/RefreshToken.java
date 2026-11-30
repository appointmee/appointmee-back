package com.gg.turnlook.auth.refresh;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
/**
 * Refresh token persistido por usuario.
 * Solo se guarda el hash del token opaco; la restricción unique por usuario garantiza una sesión renovable activa por cuenta.
 */
@Entity
@Table(name = "refresh_tokens")
@Getter @Setter
public class RefreshToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Usuario dueño del refresh token; relación única por usuario. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private Usuario usuario;
    /** Hash SHA-256 del refresh token entregado al cliente. */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;
    /** Instante de vencimiento absoluto del refresh token. */
    @Column(name = "fecha_vencimiento", nullable = false)
    private Instant fechaVencimiento;

}
