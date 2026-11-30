package com.gg.turnlook.features.payment;

import com.gg.turnlook.features.pago.Pago;
import com.gg.turnlook.features.payment.comandos.CrearCobroCommand;
import com.gg.turnlook.features.payment.records.CobroCreado;
import com.gg.turnlook.features.payment.records.PagoProveedor;


/**
 * Puerto de cobro. La lógica de negocio depende de este contrato, nunca de
 * Mercado Pago ni de su SDK. Los estados ya vienen traducidos a PaymentState.
 */
public interface PaymentGateway {

    /**
     * Crea un cobro en el proveedor y devuelve los datos ya traducidos al dominio.
     *
     * @param command importe, moneda, referencia y clave de idempotencia del cobro
     * @return enlace de pago y estado inicial del cobro
     * @throws PaymentProviderException si falla la comunicación con el proveedor
     */
    CobroCreado crearCobro(CrearCobroCommand command);

    /**
     * Consulta el estado actual de un pago en el proveedor.
     *
     * @param proveedorReferencia identificador del pago en el proveedor
     * @return estado traducido a {@link PaymentState}, sin tipos del proveedor
     * @throws PaymentProviderException si falla la comunicación con el proveedor
     */
    PagoProveedor consultarPago(String proveedorReferencia);
}
