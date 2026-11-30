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






/**
 * API de servicios. Las operaciones de escritura requieren ser empleador de la
 * sucursal (o administrador para la baja); la consulta de servicios y de
 * empleados habilitados es pública.
 */
@RestController
@RequestMapping("/servicios")
@CrossOrigin(origins = "*")
public class ServicioController {



    /** Servicio con las reglas de negocio de servicios y asignaciones. */
    private final ServicioService servicioService;


    /**
     * Inicializa el controlador con el servicio de servicios.
     *
     * @param servicioService servicio de servicios
     */
    public ServicioController(ServicioService servicioService) {
        this.servicioService = servicioService;
    }


    /**
     * Crea un servicio en una sucursal del empleador autenticado.
     *
     * @param servicio datos del servicio, validados por Bean Validation
     * @param userEmail email del empleador autenticado
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PostMapping("/crear")
    public ResponseEntity<?> crearServicio(@Valid @RequestBody ServicioCrearDTO servicio,
                                           @AuthenticationPrincipal String userEmail) {

        servicioService.crearServicio(servicio, userEmail);
        return ResponseEntity.ok().body("Se creó el servicio");
    }



    /**
     * Modifica parcialmente un servicio de la sucursal del empleador.
     *
     * @param servicioId identificador del servicio
     * @param servicio campos a modificar
     * @param userEmail email del empleador autenticado
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PatchMapping("/modificar/{servicioId}")
    public ResponseEntity<?> modificarServicio(@PathVariable("servicioId") Integer servicioId,
                                               @Valid @RequestBody ServicioModificarDTO servicio,
                                               @AuthenticationPrincipal String userEmail) {

        servicioService.modificarServicio(servicio, servicioId, userEmail);
        return ResponseEntity.ok().body("Se modificó el servicio correctamente");
    }


    /**
     * Da de baja un servicio. El servicio distingue al administrador del
     * empleador para relajar la comprobación de propiedad de la sucursal.
     *
     * @param servicioId identificador del servicio
     * @param empleadorEmail email del usuario autenticado
     * @param authentication autoridades del usuario, usadas para detectar al administrador
     * @return mensaje de confirmación
     */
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


    /**
     * Servicios activos de una sucursal, con puntuación agregada.
     *
     * @param idSucursal identificador de la sucursal
     * @return resúmenes de servicios
     */
    @GetMapping("/listar/sucursal/{idSucursal}")
    public ResponseEntity<?> listarServicios(@PathVariable("idSucursal") Integer idSucursal) {

        return ResponseEntity.ok().body(servicioService.listarServiciosSucursal(idSucursal));
    }


    /**
     * Detalle público de un servicio vigente de una sucursal vigente.
     *
     * @param servicioId identificador del servicio
     * @return detalle con foto, puntuaciones y datos de la sucursal
     */
    @GetMapping("/{servicioId}")
    public ResponseEntity<?> listarServiciosPorId(
            @PathVariable("servicioId") Integer servicioId) {

        return ResponseEntity.ok().body(servicioService.verServicioPorId(servicioId));
    }

    /**
     * Empleados de la sucursal con indicador de asignación al servicio.
     *
     * @param servicioId identificador del servicio
     * @param empleadorEmail email del empleador autenticado
     * @return empleados activos de la sucursal y su estado de asignación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/{servicioId}/empleados-asignaciones")
    public ResponseEntity<?> listarAsignacionesServicio(
            @PathVariable("servicioId") Integer servicioId,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(
                servicioService.listarAsignacionesServicio(servicioId, empleadorEmail));
    }

    /**
     * Reemplaza las asignaciones del servicio por la lista final enviada.
     *
     * @param servicioId identificador del servicio
     * @param dto ids de los empleados que deben quedar habilitados
     * @param empleadorEmail email del empleador autenticado
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PutMapping("/{servicioId}/empleados-asignaciones")
    public ResponseEntity<?> actualizarAsignacionesServicio(
            @PathVariable("servicioId") Integer servicioId,
            @Valid @RequestBody ServicioAsignacionesActualizarDTO dto,
            @AuthenticationPrincipal String empleadorEmail) {

        servicioService.actualizarAsignacionesServicio(servicioId, dto, empleadorEmail);
        return ResponseEntity.ok().body("Se actualizaron las asignaciones del servicio");
    }

    /**
     * Empleados habilitados para reservar el servicio. {@code fecha} es opcional
     * para no romper clientes existentes; cuando se envía se excluyen también
     * los empleados que no trabajan ese día.
     *
     * @param servicioId identificador del servicio
     * @param fecha fecha de la reserva, en formato ISO (yyyy-MM-dd), o {@code null}
     * @return empleados disponibles con foto y puntuaciones
     */
    @GetMapping("/{servicioId}/empleados-habilitados")
    public ResponseEntity<?> listarEmpleadosHabilitados(
            @PathVariable("servicioId") Integer servicioId,
            @RequestParam(name = "fecha", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {

        return ResponseEntity.ok().body(
                servicioService.listarEmpleadosHabilitadosParaReserva(servicioId, fecha));
    }


}




