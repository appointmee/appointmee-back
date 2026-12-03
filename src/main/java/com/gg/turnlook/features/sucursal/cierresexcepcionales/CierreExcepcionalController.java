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

/**
 * Configuración de cierres excepcionales del panel del empleador. El rol se
 * restringe en la clase y la pertenencia a la sucursal se valida en el servicio.
 */
@RestController
@RequestMapping("/sucursales/{sucursalId}/cierres-excepcionales")
@PreAuthorize("hasRole('EMPLEADOR')")
public class CierreExcepcionalController {

    private final CierreExcepcionalService service;

    /**
     * @param service servicio de cierres excepcionales
     */
    public CierreExcepcionalController(CierreExcepcionalService service) {
        this.service = service;
    }

    /**
     * Devuelve todas las fechas cerradas de la sucursal.
     *
     * @param sucursalId sucursal consultada
     * @param empleadorEmail email del principal autenticado
     * @return estado completo de los cierres
     */
    @GetMapping
    public ResponseEntity<SucursalCierresExcepcionalesDTO> listar(
            @PathVariable("sucursalId") Integer sucursalId,
            @AuthenticationPrincipal String empleadorEmail) {
        return ResponseEntity.ok(service.listar(sucursalId, empleadorEmail));
    }

    /**
     * Reemplaza el conjunto completo de fechas cerradas. Las nuevas cancelan
     * los turnos de esa fecha; las que se quitan no restauran turnos previos.
     *
     * @param sucursalId sucursal a configurar
     * @param dto conjunto final de fechas
     * @param empleadorEmail email del principal autenticado
     * @return estado persistido
     */
    @PutMapping
    public ResponseEntity<?> actualizar(
            @PathVariable("sucursalId") Integer sucursalId,
            @Valid @RequestBody SucursalCierresExcepcionalesDTO dto,
            @AuthenticationPrincipal String empleadorEmail) {
        return ResponseEntity.ok(service.actualizar(sucursalId, dto, empleadorEmail));
    }
}
