package com.gg.turnlook.features.mercadopago.api;

/** Cliente HTTP del proveedor. Aísla el REST del adaptador de dominio. */
public interface MercadoPagoApi {

    /**
     * Crea una preferencia de checkout en el proveedor.
     *
     * @param request ítems, referencia externa y URL de notificación
     * @param accessToken token de aplicación, nunca expuesto al frontend
     * @param idempotencyKey clave que evita preferencias duplicadas ante reintentos
     * @return identificador de la preferencia y URL de checkout
     */
    PreferenciaResponse crearPreferencia(PreferenciaRequest request, String accessToken,
                                         String idempotencyKey);

    /**
     * Obtiene el estado actual de un pago del proveedor.
     *
     * @param paymentId identificador del pago en Mercado Pago
     * @param accessToken token de aplicación
     * @return datos crudos del pago, a traducir por el adaptador
     */
    PagoApiResponse obtenerPago(String paymentId, String accessToken);
}
