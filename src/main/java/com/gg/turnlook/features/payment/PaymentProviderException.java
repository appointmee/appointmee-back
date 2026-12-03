package com.gg.turnlook.features.payment;

/** Error de integración con el proveedor, ya traducido al dominio. */
public class PaymentProviderException extends RuntimeException {

    /**
     * @param message descripción de la operación que falló
     * @param cause excepción original de la capa HTTP del proveedor
     */
    public PaymentProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
