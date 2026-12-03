package com.gg.turnlook.features.pago;

/** Ambiente de la integración con el proveedor de pago. */
public enum PaymentEnvironment {
    /** Sandbox del proveedor; es el valor por defecto de la configuración. */
    TEST,
    /** Credenciales y cobros reales. */
    PRODUCTION
}
