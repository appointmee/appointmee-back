package com.gg.turnlook.features.solicitud.empleador;

import com.gg.turnlook.features.solicitud.empleador.dto.PaginaSolicitudesEmpleadorDTO;
import com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorCrearDTO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;




/**
 * API de solicitudes para ser empleador. El alta está abierta a usuarios sin
 * rol de empleador o administrador; la resolución es exclusiva de administrador
 * y el detalle se autoriza en el servicio por propietario o rol administrador.
 */
@RestController
@RequestMapping("/solicitudes-empleador")
@CrossOrigin(origins = "*")
public class SolicitudEmpleadorController {


    /** Servicio con las reglas de negocio del alta y la resolución. */
    private final SolicitudEmpleadorService solicitudEmpleadorService;


    /**
     * Inicializa el controlador con el servicio de solicitudes.
     *
     * @param solicitudEmpleadorService servicio de solicitudes de empleador
     */
    public SolicitudEmpleadorController(SolicitudEmpleadorService solicitudEmpleadorService) {
        this.solicitudEmpleadorService = solicitudEmpleadorService;
    }


    /**
     * Envía una solicitud en nombre del usuario autenticado.
     *
     * @param solicitudEmpleador motivo y ubicaciones propuestas, validados por Bean Validation
     * @param userEmail email del solicitante
     * @return mensaje de confirmación
     */
    @PreAuthorize("!hasAnyRole('ADMINISTRADOR', 'EMPLEADOR')")
    @PostMapping("/solicitar")
    public ResponseEntity<?> solicitarSerEmpleador(
            @Valid @RequestBody SolicitudEmpleadorCrearDTO solicitudEmpleador,
            @AuthenticationPrincipal String userEmail) {

        solicitudEmpleadorService.registrarSolicitud(solicitudEmpleador, userEmail);
        return ResponseEntity.ok().body("Se registró tu solicitud");
    }


    /**
     * Listado administrativo paginado. {@code estado} es opcional; {@code page}
     * empieza en 0 y {@code size} por defecto es 10. Los parámetros se validan
     * en el servicio, que fija el tamaño de página.
     *
     * @param estado filtro opcional por estado
     * @param page índice de página recibido como texto
     * @param size tamaño recibido como texto y validado por el servicio
     * @return página de resúmenes
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @GetMapping("/listar")
    public ResponseEntity<PaginaSolicitudesEmpleadorDTO> listarSolicitudesEmpleador(
            @RequestParam(value = "estado", required = false) String estado,
            @RequestParam(value = "page", defaultValue = "0") String page,
            @RequestParam(value = "size", defaultValue = "10") String size) {

        return ResponseEntity.ok().body(
                solicitudEmpleadorService.listarSolicitudesAdministrativas(estado, page, size));
    }


    /**
     * Vista previa de las solicitudes enviadas por el usuario autenticado.
     *
     * @param userEmail email del solicitante
     * @return resúmenes recientes e indicador de más historial
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propias")
    public ResponseEntity<?> listarSolicitudesEmpleadorPropias(
            @AuthenticationPrincipal String userEmail) {

        return ResponseEntity.ok().body(
                solicitudEmpleadorService.listarSolicitudesPropias(userEmail));
    }

    /**
     * Historial completo del usuario, de 10 solicitudes por página.
     *
     * @param userEmail email del solicitante
     * @param page índice de página recibido como texto
     * @return página de resúmenes del usuario
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propias/paginado")
    public ResponseEntity<?> listarSolicitudesEmpleadorPropiasPaginadas(
            @AuthenticationPrincipal String userEmail,
            @RequestParam(name = "page", defaultValue = "0") String page) {

        return ResponseEntity.ok().body(
                solicitudEmpleadorService.listarSolicitudesPropiasPaginadas(userEmail, page));
    }


    /**
     * Detalle de la solicitud. No lleva {@code PreAuthorize}: el servicio
     * comprueba que el usuario sea el solicitante o un administrador.
     *
     * @param solicitudId identificador de la solicitud
     * @param userEmail email del usuario autenticado
     * @return detalle con solicitante y ubicaciones
     */
    @GetMapping("/{solicitudId}/detalles")
    public ResponseEntity<?> verDetallesSolicitud(
            @PathVariable("solicitudId") Integer solicitudId,
            @AuthenticationPrincipal String userEmail) {

        return  ResponseEntity.ok().body(
                solicitudEmpleadorService.verDetallesSolicitud(solicitudId, userEmail));
    }


    /**
     * Aprueba una solicitud pendiente y otorga el rol EMPLEADOR.
     *
     * @param solicitudId identificador de la solicitud
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PatchMapping("/{solicitudId}/aprobar")
    public ResponseEntity<?> aprobarSolicitudEmpleador(
            @PathVariable("solicitudId") Integer solicitudId) {

        solicitudEmpleadorService.aprobarSolicitud(solicitudId);
        return ResponseEntity.ok().body("Se aprobó la solicitud");
    }


    /**
     * Rechaza una solicitud pendiente; el usuario puede volver a solicitar el rol.
     *
     * @param solicitudId identificador de la solicitud
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PatchMapping("/{solicitudId}/rechazar")
    public ResponseEntity<?> rechazarSolicitudEmpleador(
            @PathVariable("solicitudId") Integer solicitudId) {

        solicitudEmpleadorService.rechazarSolicitud(solicitudId);
        return ResponseEntity.ok().body("Se rechazó la solicitud");
    }


}
