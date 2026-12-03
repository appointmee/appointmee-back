package com.gg.turnlook.features.notificacion;

import com.gg.turnlook.features.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/notificaciones/push")
@RequiredArgsConstructor
public class PushSubscriptionController {
    private final UsuarioRepository usuarioRepository;
    private final WebPushService service;
    private final WebPushProperties properties;

    @GetMapping("/public-key")
    public ResponseEntity<Map<String, String>> publicKey() {
        return ResponseEntity.ok(Map.of("publicKey",
                properties.getPublicKey() == null ? "" : properties.getPublicKey()));
    }

    @PostMapping("/subscription")
    public ResponseEntity<Void> registrar(@AuthenticationPrincipal String email,
                                          @RequestBody PushSubscriptionRequest request) {
        var usuario = usuarioRepository.findByEmailAndActivoTrue(email)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no disponible"));
        service.registrar(email, request, usuario);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/subscription")
    public ResponseEntity<Void> eliminar(@AuthenticationPrincipal String email,
                                         @RequestParam String endpoint) {
        service.eliminar(email, endpoint);
        return ResponseEntity.noContent().build();
    }
}
