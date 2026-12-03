package com.gg.turnlook.features.pago;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Configuración de cobro por sucursal y proveedor; la combinación sucursal/proveedor es única. */
public interface PaymentConfigurationRepository extends JpaRepository<PaymentConfiguration, Integer> {

    /**
     * Configuración vigente de un proveedor para una sucursal.
     *
     * @param sucursalId sucursal acreedora
     * @param providerCode código del adaptador, por ejemplo {@code MERCADOPAGO}
     * @return la configuración, si existe
     */
    Optional<PaymentConfiguration> findBySucursalIdAndProviderCode(Integer sucursalId, String providerCode);

    /** Configuraciones habilitadas de la sucursal, sin importar el proveedor. */
    List<PaymentConfiguration> findBySucursalIdAndActiveTrue(Integer sucursalId);
}
