package com.gg.turnlook.features.servicio;

import com.gg.turnlook.features.servicio.dto.ServicioAsignacionesActualizarDTO;
import com.gg.turnlook.features.servicio.dto.ServicioCrearDTO;
import com.gg.turnlook.features.servicio.dto.ServicioModificarDTO;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;






@RestController
@RequestMapping("/servicios")
@CrossOrigin(origins = "*")
public class ServicioController {



    private final ServicioService servicioService;


    public ServicioController(ServicioService servicioService) {
        this.servicioService = servicioService;
    }


    /// ENDPOINTS



    @PreAuthorize("hasRole('EMPLEADOR')")
    @PostMapping("/crear")
    public ResponseEntity<?> crearServicio(@Valid @RequestBody ServicioCrearDTO servicio,
                                           @AuthenticationPrincipal String userEmail) {

        servicioService.crearServicio(servicio, userEmail);
        return ResponseEntity.ok().body("Se creó el servicio");
    }



    @PreAuthorize("hasRole('EMPLEADOR')")
    @PatchMapping("/modificar/{servicioId}")
    public ResponseEntity<?> modificarServicio(@PathVariable("servicioId") Integer servicioId,
                                               @Valid @RequestBody ServicioModificarDTO servicio,
                                               @AuthenticationPrincipal String userEmail) {

        servicioService.modificarServicio(servicio, servicioId, userEmail);
        return ResponseEntity.ok().body("Se modificó el servicio correctamente");
    }


    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'EMPLEADOR')")
    @DeleteMapping("/eliminar/{servicioId}")
    public ResponseEntity<?> eliminarServicio(@PathVariable("servicioId") Integer servicioId,
                                              @AuthenticationPrincipal String empleadorEmail,
                                              Authentication authentication) {

        boolean esAdministrador = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMINISTRADOR".equals(authority.getAuthority()));
        servicioService.eliminarServicio(servicioId, empleadorEmail, esAdministrador);
        return ResponseEntity.ok().body("Se elimino el servicio correctamente");
    }


    @GetMapping("/listar/sucursal/{idSucursal}")
    public ResponseEntity<?> listarServicios(@PathVariable("idSucursal") Integer idSucursal) {

        return ResponseEntity.ok().body(servicioService.listarServiciosSucursal(idSucursal));
    }


    @GetMapping("/{servicioId}")
    public ResponseEntity<?> listarServiciosPorId(
            @PathVariable("servicioId") Integer servicioId) {

        return ResponseEntity.ok().body(servicioService.verServicioPorId(servicioId));
    }

    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/{servicioId}/empleados-asignaciones")
    public ResponseEntity<?> listarAsignacionesServicio(
            @PathVariable("servicioId") Integer servicioId,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(
                servicioService.listarAsignacionesServicio(servicioId, empleadorEmail));
    }

    @PreAuthorize("hasRole('EMPLEADOR')")
    @PutMapping("/{servicioId}/empleados-asignaciones")
    public ResponseEntity<?> actualizarAsignacionesServicio(
            @PathVariable("servicioId") Integer servicioId,
            @Valid @RequestBody ServicioAsignacionesActualizarDTO dto,
            @AuthenticationPrincipal String empleadorEmail) {

        servicioService.actualizarAsignacionesServicio(servicioId, dto, empleadorEmail);
        return ResponseEntity.ok().body("Se actualizaron las asignaciones del servicio");
    }

    /// `fecha` es opcional para no romper clientes existentes; cuando se
    /// envia, ademas se excluyen los empleados que no trabajan ese dia.
    @GetMapping("/{servicioId}/empleados-habilitados")
    public ResponseEntity<?> listarEmpleadosHabilitados(
            @PathVariable("servicioId") Integer servicioId,
            @RequestParam(name = "fecha", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {

        return ResponseEntity.ok().body(
                servicioService.listarEmpleadosHabilitadosParaReserva(servicioId, fecha));
    }


}




