package com.gg.turnlook.features.verificacion;

import com.gg.turnlook.features.verificacion.enums.CanalVerificacion;

/** Contrato de los proveedores de envío de códigos, resueltos por canal. */
public interface CanalEnvioService {

    /** @return el canal que implementa este servicio. */
    CanalVerificacion getCanal();

    /**
     * Envía el código al destinatario.
     *
     * @param destinatario email o teléfono según el canal
     * @param codigo código en claro, generado por el servicio de verificación
     */
    void enviarCodigo(String destinatario,String codigo);


}
