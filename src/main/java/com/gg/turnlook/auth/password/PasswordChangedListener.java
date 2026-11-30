package com.gg.turnlook.auth.password;

import com.gg.turnlook.features.verificacion.canalEnvio.EmailService;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClientException;

/**
 * Escucha cambios de contraseña confirmados para enviar un aviso de seguridad por email.
 */
@Component
@RequiredArgsConstructor
public class PasswordChangedListener {
    private final EmailService email;

    /**
     * Envía el aviso de cambio de contraseña después del commit de la transacción.
     * Si el proveedor de correo falla, se registra la advertencia sin revertir el cambio ya persistido.
     *
     * @param event evento con el email afectado
     */
    @TransactionalEventListener
    public void avisar(PasswordChangedEvent event) {
        try {
            email.enviarAvisoCambioPassword(event.email());
        } catch (RestClientException exception) {
            LoggerFactory.getLogger(PasswordChangedListener.class)
                    .warn("No se pudo enviar el aviso de cambio de contraseña");
        }
    }
}
