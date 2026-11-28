package com.gg.turnlook.features.sucursal.diaslaborables;

import com.gg.turnlook.features.sucursal.diaslaborables.dto.SucursalDiasLaborablesActualizarDTO;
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
@RequestMapping("/sucursales/{sucursalId}/empleados")
@PreAuthorize("hasRole('EMPLEADOR')")
public class EmpleadoDiasLaborablesController {

    private final EmpleadoDiasLaborablesService service;

    public EmpleadoDiasLaborablesController(EmpleadoDiasLaborablesService service) {
        this.service = service;
    }

    @GetMapping("/dias-laborables")
    public ResponseEntity<?> listar(@PathVariable("sucursalId") Integer sucursalId,
                                    @AuthenticationPrincipal String empleadorEmail) {
        return ResponseEntity.ok(service.listarPorSucursal(sucursalId, empleadorEmail));
    }

    @PutMapping("/dias-laborables")
    public ResponseEntity<?> actualizar(
            @PathVariable("sucursalId") Integer sucursalId,
            @Valid @RequestBody SucursalDiasLaborablesActualizarDTO dto,
            @AuthenticationPrincipal String empleadorEmail) {
        service.actualizar(sucursalId, dto, empleadorEmail);
        return ResponseEntity.ok().body("Se actualizaron los dias laborables");
    }
}
