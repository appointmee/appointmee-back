package com.gg.turnlook.features.pago;

import com.gg.turnlook.features.sucursal.Sucursal;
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
import jakarta.persistence.Table;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** Configuración de cobro por sucursal y proveedor. */
@Entity
@Table(name = "payment_configurations")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sucursal_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Sucursal sucursal;

    /** Código del adaptador seleccionado para la sucursal. */
    @Column(name = "provider_code", nullable = false, length = 30)
    private String providerCode = "MERCADOPAGO";

    /** Identificador lógico de la cuenta del proveedor asociada a esta sucursal. */
    @Column(name = "account_reference", nullable = false, length = 100)
    private String accountReference;

    /** Indica si el local completó la vinculación OAuth con Mercado Pago. */
    @Column(name = "oauth_connected", nullable = false)
    private boolean oauthConnected;

    /** Identificador público de la cuenta vinculada; nunca contiene tokens. */
    @Column(name = "oauth_account_id", length = 100)
    private String oauthAccountId;

    /** Estado temporal de OAuth, con vencimiento y uso único. */
    @Column(name = "oauth_state", length = 120)
    private String oauthState;

    @Column(name = "oauth_state_expires_at")
    private LocalDateTime oauthStateExpiresAt;

    /** Métodos habilitados separados por coma, administrados desde el backend. */
    @Column(name = "enabled_methods", length = 500)
    private String enabledMethods = "credit_card,debit_card,account_money";

    /** Sandbox o producción; define con qué credenciales opera el adaptador. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentEnvironment environment = PaymentEnvironment.TEST;

    /** Permite deshabilitar un proveedor sin borrar su configuración histórica. */
    @Column(nullable = false)
    private boolean active = true;

    @PrePersist
    void completarCuentaSandbox() {
        if (accountReference == null || accountReference.isBlank()) {
            accountReference = sucursal == null || sucursal.getId() == null
                    ? "sandbox-default"
                    : "sandbox-sucursal-" + sucursal.getId();
        }
    }
}
