package com.gg.turnlook.features.usuario;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint autenticado de cambio de correo en dos pasos: solicitud de código al
 * correo nuevo y confirmación de ese código desde la sesión vigente.
 */
@RestController
@RequestMapping("/usuarios/cambio-email")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class CambioCorreoController {
    private final CambioCorreoService cambios;

    /**
     * Envía un código al correo nuevo y deja la solicitud pendiente.
     *
     * @param actual correo de la sesión autenticada
     * @param solicitud correo destino validado
     * @return 202 Accepted sin cuerpo
     */
    @PostMapping("/solicitar")
    public ResponseEntity<Void> solicitar(@AuthenticationPrincipal String actual,
            @Valid @RequestBody Solicitud solicitud) {
        cambios.solicitar(actual, solicitud.email());
        return ResponseEntity.accepted().build();
    }

    /**
     * Confirma el cambio y cierra las sesiones anteriores.
     *
     * @param actual correo de la sesión autenticada
     * @param confirmacion correo destino y código de seis dígitos
     * @return 204 No Content sin cuerpo
     */
    @PostMapping("/confirmar")
    public ResponseEntity<Void> confirmar(@AuthenticationPrincipal String actual,
            @Valid @RequestBody Confirmacion confirmacion) {
        cambios.confirmar(actual, confirmacion.email(), confirmacion.codigo());
        return ResponseEntity.noContent().build();
    }

    /** @param email correo nuevo al que se enviará el código. */
    public record Solicitud(
            @NotBlank @Email @Size(min = 8, max = 150) String email) {}

    /**
     * @param email correo nuevo que se quiere confirmar
     * @param codigo código de seis dígitos enviado a ese correo
     */
    public record Confirmacion(
            @NotBlank @Email @Size(min = 8, max = 150) String email,
            @NotBlank @Pattern(regexp = "[0-9]{6}") String codigo) {}
}
