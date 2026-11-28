package com.gg.turnlook.features.sucursal.cierresexcepcionales;

import com.gg.turnlook.features.sucursal.cierresexcepcionales.dto.SucursalCierresExcepcionalesDTO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/sucursales/{sucursalId}/cierres-excepcionales")
@PreAuthorize("hasRole('EMPLEADOR')")
public class CierreExcepcionalController {

    private final CierreExcepcionalService service;

    public CierreExcepcionalController(CierreExcepcionalService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<SucursalCierresExcepcionalesDTO> listar(
            @PathVariable("sucursalId") Integer sucursalId,
            @AuthenticationPrincipal String empleadorEmail) {
        return ResponseEntity.ok(service.listar(sucursalId, empleadorEmail));
    }

    @PutMapping
    public ResponseEntity<?> actualizar(
            @PathVariable("sucursalId") Integer sucursalId,
            @Valid @RequestBody SucursalCierresExcepcionalesDTO dto,
            @AuthenticationPrincipal String empleadorEmail) {
        return ResponseEntity.ok(service.actualizar(sucursalId, dto, empleadorEmail));
    }
}
