package com.gg.turnlook.features.turno;

import com.gg.turnlook.features.resenia.dto.ReseniaCrearDTO;
import com.gg.turnlook.features.turno.dto.TurnoCrearDTO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;








@RestController
@RequestMapping("/turnos")
@CrossOrigin(origins = "*")
public class TurnoController {


    private final TurnoService turnoService;



    public TurnoController(TurnoService turnoService) {
        this.turnoService = turnoService;
    }


    /// ENDPOINTS


    @PreAuthorize("hasRole('CLIENTE')")
    @PostMapping("/registrar")
    public ResponseEntity<?> registrarTurno(@Valid @RequestBody TurnoCrearDTO turno,
                                            @AuthenticationPrincipal String clienteEmail) {

        turnoService.registrarTurno(turno, clienteEmail);
        return ResponseEntity.ok().body("Se reserv├│ el turno correctamente");
    }


    @GetMapping("/disponibilidad/empleado/{empleadoId}/servicio/{servicioId}")
    public ResponseEntity<?> verDisponibilidad(@PathVariable("empleadoId") Integer empleadoId,
                                               @PathVariable("servicioId") Integer servicioId,
                                               @AuthenticationPrincipal String clienteEmail) {

        return ResponseEntity.ok().body(
                turnoService.verDisponibilidad(empleadoId, servicioId, clienteEmail));
    }


    // ver si tambien EMPLEADO puede jojujujaja
    @PreAuthorize("hasRole('EMPLEADOR')")
    @DeleteMapping("/cancelar/{turnoId}")
    public ResponseEntity<?> cancelarTurno(@PathVariable("turnoId") Integer turnoId,
                                           @AuthenticationPrincipal String empleadorEmail) {

        turnoService.cancelarTurno(turnoId, empleadorEmail);
        return ResponseEntity.ok().body("Se cancel├│ el turno correctamente");
    }


    @PreAuthorize("hasAnyRole('EMPLEADOR','EMPLEADO')")
    @PatchMapping("/finalizar/{turnoId}")
    public ResponseEntity<?> finalizarTurno(@PathVariable("turnoId") Integer turnoId,
                                            @AuthenticationPrincipal String userEmail) {

        turnoService.finalizarTurno(turnoId, userEmail);
        return ResponseEntity.ok().body("Se finaliz├│ el turno correctamente");
    }


    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/de-sucursal/{sucursalId}")
    public ResponseEntity<?> listarTurnosPorSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(turnoService.listarTurnosPorSucursal(
                sucursalId, empleadorEmail, estadoTurno));
    }

    /** Historial paginado de una sucursal: 10 turnos por pagina. */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/de-sucursal/{sucursalId}/paginado")
    public ResponseEntity<?> listarTurnosPorSucursalPaginados(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam EstadoTurno estadoTurno,
            @RequestParam(name = "page", defaultValue = "0") String page,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(turnoService.listarTurnosPorSucursalPaginado(
                sucursalId, empleadorEmail, estadoTurno, page));
    }

    /** Agenda diaria del historial de sucursal (por día). */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/de-sucursal/{sucursalId}/agenda-dia")
    public ResponseEntity<?> listarAgendaSucursalDia(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam("fecha") java.time.LocalDate fecha,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(turnoService.listarAgendaSucursalPorDia(
                sucursalId, empleadorEmail, fecha, estadoTurno));
    }

    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/de-sucursal/{sucursalId}/agenda-dias")
    public ResponseEntity<?> listarDiasAgendaSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam("desde") java.time.LocalDate desde,
            @RequestParam("hasta") java.time.LocalDate hasta,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadorEmail) {
        return ResponseEntity.ok().body(turnoService.listarDiasConTurnoSucursal(
                sucursalId, empleadorEmail, desde, hasta, estadoTurno));
    }

    /** Agenda diaria del historial de sucursal + empleados que trabajan ese día (para columnas). */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/de-sucursal/{sucursalId}/agenda-dia-empleados")
    public ResponseEntity<?> listarAgendaSucursalDiaEmpleados(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam("fecha") java.time.LocalDate fecha,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(turnoService.listarAgendaSucursalDiaEmpleados(
                sucursalId, empleadorEmail, fecha, estadoTurno));
    }


    @PreAuthorize("hasRole('EMPLEADO')")
    @GetMapping("/de-sucursal/{sucursalId}/propios")
    public ResponseEntity<?> listarTurnosPropiosDeSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadoEmail) {

        return ResponseEntity.ok().body(turnoService.listarTurnosPropiosPorSucursal(
                sucursalId, empleadoEmail, estadoTurno));
    }

    /** Turnos asignados paginados: 10 por pagina. */
    @PreAuthorize("hasRole('EMPLEADO')")
    @GetMapping("/de-sucursal/{sucursalId}/propios/paginado")
    public ResponseEntity<?> listarTurnosPropiosDeSucursalPaginados(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam EstadoTurno estadoTurno,
            @RequestParam(name = "page", defaultValue = "0") String page,
            @AuthenticationPrincipal String empleadoEmail) {

        return ResponseEntity.ok().body(turnoService.listarTurnosPropiosPorSucursalPaginado(
                sucursalId, empleadoEmail, estadoTurno, page));
    }

    /** Agenda diaria de turnos asignados al empleado en la sucursal (por día). */
    @PreAuthorize("hasRole('EMPLEADO')")
    @GetMapping("/de-sucursal/{sucursalId}/propios/agenda-dia")
    public ResponseEntity<?> listarAgendaPropiaSucursalDia(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam("fecha") java.time.LocalDate fecha,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadoEmail) {

        return ResponseEntity.ok().body(turnoService.listarAgendaEmpleadoSucursalPorDia(
                sucursalId, empleadoEmail, fecha, estadoTurno));
    }

    @PreAuthorize("hasRole('EMPLEADO')")
    @GetMapping("/de-sucursal/{sucursalId}/propios/agenda-dias")
    public ResponseEntity<?> listarDiasAgendaPropiaSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam("desde") java.time.LocalDate desde,
            @RequestParam("hasta") java.time.LocalDate hasta,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadoEmail) {
        return ResponseEntity.ok().body(turnoService.listarDiasConTurnoEmpleadoSucursal(
                sucursalId, empleadoEmail, desde, hasta, estadoTurno));
    }


    @PreAuthorize("hasAnyRole('EMPLEADOR','EMPLEADO')")
    @GetMapping("/de-sucursal/detalles/{turnoId}")
    public ResponseEntity<?> verDetallesTurnosPorSucursal(
            @PathVariable("turnoId") Integer turnoId,
            @AuthenticationPrincipal String userEmail) {

        return ResponseEntity.ok().body(turnoService.verDetalleTurnoPorSucursal(
                turnoId, userEmail));
    }


    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propios")
    public ResponseEntity<?> listarTurnosPropios(@AuthenticationPrincipal String clienteEmail) {

        return ResponseEntity.ok().body(turnoService.listarTurnosPorCliente(clienteEmail));
    }

    /** Mis turnos paginados: 10 por pagina, filtro opcional y orden actual. */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propios/paginado")
    public ResponseEntity<?> listarTurnosPropiosPaginados(
            @AuthenticationPrincipal String clienteEmail,
            @RequestParam(name = "page", defaultValue = "0") String page,
            @RequestParam(name = "estadoTurno", required = false) EstadoTurno estadoTurno) {

        return ResponseEntity.ok().body(
                turnoService.listarTurnosPorClientePaginado(clienteEmail, estadoTurno, page));
    }

    /** Agenda diaria del cliente: turnos del día seleccionado (consulta por fecha, sin cargar el mes). */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propios/agenda-dia")
    public ResponseEntity<?> listarAgendaPropiaDia(
            @AuthenticationPrincipal String clienteEmail,
            @RequestParam("fecha") java.time.LocalDate fecha,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno) {

        return ResponseEntity.ok().body(
                turnoService.listarAgendaClientePorDia(clienteEmail, fecha, estadoTurno));
    }

    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propios/agenda-dias")
    public ResponseEntity<?> listarDiasAgendaPropia(
            @AuthenticationPrincipal String clienteEmail,
            @RequestParam("desde") java.time.LocalDate desde,
            @RequestParam("hasta") java.time.LocalDate hasta,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno) {

        return ResponseEntity.ok().body(
                turnoService.listarDiasConTurnoCliente(clienteEmail, desde, hasta, estadoTurno));
    }


    @PreAuthorize("hasAnyRole('CLIENTE')")
    @GetMapping("/propios/detalles/{turnoId}")
    public ResponseEntity<?> verDetallesTurnosPropios(
            @PathVariable("turnoId") Integer turnoId,
            @AuthenticationPrincipal String clienteEmail) {

        return ResponseEntity.ok().body(turnoService.verDetalleTurnoPropio(
                clienteEmail, turnoId));
    }


    @PreAuthorize("hasRole('CLIENTE')")
    @PostMapping("/{turnoId}/resenia")
    public ResponseEntity<?> reseniarTurnoPropio(@PathVariable("turnoId") Integer turnoId,
                                                 @Valid @RequestBody ReseniaCrearDTO resenia,
                                                 @AuthenticationPrincipal String clienteEmail) {

        turnoService.reseniarTurno(turnoId, resenia, clienteEmail);
        return ResponseEntity.ok().body("Rese├▒a guardada correctamente");
    }

}




