package com.gg.turnlook.features.solicitud.empleado;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;




/**
 * API de invitaciones de empleado. El empleador consulta las invitaciones
 * enviadas por sus sucursales y el invitado consulta las recibidas y decide
 * si las acepta o rechaza.
 */
@RestController
@RequestMapping("/solicitudes-empleado")
@CrossOrigin(origins = "*")
public class SolicitudEmpleadoController {


    /** Servicio con las reglas de negocio de las invitaciones. */
    private final SolicitudEmpleadoService solicitudEmpleadoService;


    /**
     * Inicializa el controlador con el servicio de invitaciones.
     *
     * @param solicitudEmpleadoService servicio de solicitudes de empleado
     */
    public SolicitudEmpleadoController(SolicitudEmpleadoService solicitudEmpleadoService) {
        this.solicitudEmpleadoService = solicitudEmpleadoService;
    }


    /**
     * Vista previa de las 3 invitaciones más recientes enviadas por la sucursal.
     *
     * @param sucursalId identificador de la sucursal
     * @param empleadorEmail email del empleador autenticado
     * @return resúmenes recientes e indicador de más historial
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/enviadas/sucursal/{sucursalId}")
    public ResponseEntity<?> listarSolicitudesEnviadasPorSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(
                solicitudEmpleadoService.listarSolicitudesEnviadas(sucursalId, empleadorEmail));
    }

    /**
     * Historial completo de invitaciones enviadas, de 10 por página.
     *
     * @param sucursalId identificador de la sucursal
     * @param empleadorEmail email del empleador autenticado
     * @param page índice de página recibido como texto
     * @return página de resúmenes
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/enviadas/sucursal/{sucursalId}/paginado")
    public ResponseEntity<?> listarSolicitudesEnviadasPorSucursalPaginadas(
            @PathVariable("sucursalId") Integer sucursalId,
            @AuthenticationPrincipal String empleadorEmail,
            @RequestParam(name = "page", defaultValue = "0") String page) {

        return ResponseEntity.ok().body(
                solicitudEmpleadoService.listarSolicitudesEnviadasPaginadas(
                        sucursalId, empleadorEmail, page));
    }


    /**
     * Vista previa de las 5 invitaciones más recientes recibidas por el usuario.
     *
     * @param userEmail email del invitado autenticado
     * @return resúmenes recientes e indicador de más historial
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/recibidas")
    public ResponseEntity<?> listarSolicitudesRecibidas(
            @AuthenticationPrincipal String userEmail) {

        return ResponseEntity.ok().body(
                solicitudEmpleadoService.listarSolicitudesRecibidas(userEmail));
    }

    /**
     * Historial completo de invitaciones recibidas, de 10 por página.
     *
     * @param userEmail email del invitado autenticado
     * @param page índice de página recibido como texto
     * @return página de resúmenes
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/recibidas/paginado")
    public ResponseEntity<?> listarSolicitudesRecibidasPaginadas(
            @AuthenticationPrincipal String userEmail,
            @RequestParam(name = "page", defaultValue = "0") String page) {

        return ResponseEntity.ok().body(
                solicitudEmpleadoService.listarSolicitudesRecibidasPaginadas(userEmail, page));
    }


    /**
     * Detalle de la invitación. El servicio restringe la lectura al invitado y
     * al empleador de la sucursal.
     *
     * @param solicitudId identificador de la invitación
     * @param userEmail email del usuario autenticado
     * @return detalle con empleado y sucursal
     */
    @GetMapping("/{solicitudId}/detalles")
    public ResponseEntity<?> verDetallesSolicitud(
            @PathVariable("solicitudId") Integer solicitudId,
            @AuthenticationPrincipal String userEmail) {

        return ResponseEntity.ok().body(
                solicitudEmpleadoService.verDetallesSolicitud(solicitudId, userEmail));
    }


    /**
     * Acepta la invitación: otorga el rol EMPLEADO y vincula al usuario con la
     * sucursal. La ruta se llama "aprobar" por compatibilidad con el cliente.
     *
     * @param solicitudId identificador de la invitación
     * @param userEmail email del invitado autenticado
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @PatchMapping("/{solicitudId}/aprobar")
    public ResponseEntity<?> aprobarSolicitud(
            @PathVariable("solicitudId") Integer solicitudId,
            @AuthenticationPrincipal String userEmail) {

        solicitudEmpleadoService.aceptarSolicitud(solicitudId, userEmail);
        return ResponseEntity.ok().body("Se aceptó la solicitud");
    }


    /**
     * Rechaza la invitación; el invitado no obtiene el rol ni se vincula a la sucursal.
     *
     * @param solicitudId identificador de la invitación
     * @param userEmail email del invitado autenticado
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @PatchMapping("/{solicitudId}/rechazar")
    public ResponseEntity<?> rechazarSolicitud(
            @PathVariable("solicitudId") Integer solicitudId,
            @AuthenticationPrincipal String userEmail) {

        solicitudEmpleadoService.rechazarSolicitud(solicitudId, userEmail);
        return ResponseEntity.ok().body("Se rechazó la solicitud");
    }


}




