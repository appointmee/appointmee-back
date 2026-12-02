package com.gg.turnlook.features.pago;

import com.gg.turnlook.features.sucursal.Sucursal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resuelve la cuenta sandbox configurada para una sucursal.
 *
 * <p>En sandbox se crea una configuración determinista cuando el local todavía no
 * tiene una. En producción esta operación debe reemplazarse por un alta explícita
 * de la cuenta OAuth del local.</p>
 */
@Service
public class PaymentConfigurationService {

    public static final String MERCADOPAGO = "MERCADOPAGO";

    private final PaymentConfigurationRepository repository;

    public PaymentConfigurationService(PaymentConfigurationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public PaymentConfiguration obtenerSandbox(Sucursal sucursal) {
        if (sucursal == null || sucursal.getId() == null) {
            return null;
        }
        return repository.findBySucursalIdAndProviderCode(sucursal.getId(), MERCADOPAGO)
                .orElseGet(() -> crearSandbox(sucursal));
    }

    private PaymentConfiguration crearSandbox(Sucursal sucursal) {
        PaymentConfiguration configuracion = new PaymentConfiguration();
        configuracion.setSucursal(sucursal);
        configuracion.setProviderCode(MERCADOPAGO);
        configuracion.setAccountReference("sandbox-sucursal-" + sucursal.getId());
        configuracion.setEnvironment(PaymentEnvironment.TEST);
        configuracion.setActive(true);
        return repository.save(configuracion);
    }
}
