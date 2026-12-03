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

/**
 * Configuración de días laborables por empleado desde el panel del empleador.
 * El rol se restringe en la clase y la pertenencia a la sucursal se valida en
 * el servicio antes de leer o escribir.
 */
@RestController
@RequestMapping("/sucursales/{sucursalId}/empleados")
@PreAuthorize("hasRole('EMPLEADOR')")
public class EmpleadoDiasLaborablesController {

    private final EmpleadoDiasLaborablesService service;

    /**
     * @param service servicio con la regla de negocio de días laborables
     */
    public EmpleadoDiasLaborablesController(EmpleadoDiasLaborablesService service) {
        this.service = service;
    }

    /**
     * Lista los días laborables de los empleados activos de la sucursal.
     *
     * @param sucursalId sucursal consultada
     * @param empleadorEmail email del principal autenticado
     * @return configuración por empleado
     */
    @GetMapping("/dias-laborables")
    public ResponseEntity<?> listar(@PathVariable("sucursalId") Integer sucursalId,
                                    @AuthenticationPrincipal String empleadorEmail) {
        return ResponseEntity.ok(service.listarPorSucursal(sucursalId, empleadorEmail));
    }

    /**
     * Reemplaza el estado final de los días laborables de los empleados
     * incluidos; los no incluidos conservan su configuración.
     *
     * @param sucursalId sucursal a configurar
     * @param dto cambios por empleado
     * @param empleadorEmail email del principal autenticado
     * @return mensaje de confirmación
     */
    @PutMapping("/dias-laborables")
    public ResponseEntity<?> actualizar(
            @PathVariable("sucursalId") Integer sucursalId,
            @Valid @RequestBody SucursalDiasLaborablesActualizarDTO dto,
            @AuthenticationPrincipal String empleadorEmail) {
        service.actualizar(sucursalId, dto, empleadorEmail);
        return ResponseEntity.ok().body("Se actualizaron los dias laborables");
    }
}
