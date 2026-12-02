package com.gg.turnlook.features.mercadopago;

import com.gg.turnlook.features.pago.PaymentConfiguration;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints de vinculación de una cuenta Mercado Pago por sucursal. */
@RestController
@RequestMapping("/pagos/mercadopago/oauth")
public class MercadoPagoOAuthController {

    private final MercadoPagoOAuthService service;

    public MercadoPagoOAuthController(MercadoPagoOAuthService service) {
        this.service = service;
    }

    @GetMapping("/{sucursalId}/authorize")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, String>> authorize(@PathVariable Integer sucursalId) {
        return ResponseEntity.ok(Map.of("authorizationUrl", service.iniciar(sucursalId)));
    }

    @GetMapping("/callback")
    public ResponseEntity<Map<String, String>> callback(
            @RequestParam(name = "sucursal_id") Integer sucursalId,
            @RequestParam String state,
            @RequestParam String code) {
        PaymentConfiguration configuration = service.completar(sucursalId, state, code);
        return ResponseEntity.ok(Map.of(
                "status", "connected",
                "accountReference", configuration.getAccountReference()));
    }
}
