package com.gg.turnlook.features.turno;

import com.gg.turnlook.features.resenia.dto.ReseniaCrearDTO;
import com.gg.turnlook.features.turno.dto.TurnoCrearDTO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;








/**
 * API REST de turnos: reserva, disponibilidad, cambios de estado, historiales y agendas.
 *
 * <p>La identidad se toma del principal de Spring Security; las comprobaciones de
 * pertenencia a la sucursal y de propiedad del turno se aplican en {@link TurnoService}.</p>
 */
@RestController
@RequestMapping("/turnos")
@CrossOrigin(origins = "*")
public class TurnoController {


    private final TurnoService turnoService;



    public TurnoController(TurnoService turnoService) {
        this.turnoService = turnoService;
    }


    /**
     * Reserva un turno en estado PENDIENTE para el cliente autenticado, tras validar
     * la ventana de reservas, el horario de la sucursal, la asignación del empleado,
     * los cierres y la ausencia de solapes.
     *
     * @param turno        servicio, empleado e inicio deseados
     * @param clienteEmail email del cliente autenticado
     * @return confirmación de la reserva registrada
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @PostMapping("/registrar")
    public ResponseEntity<?> registrarTurno(@Valid @RequestBody TurnoCrearDTO turno,
                                            @AuthenticationPrincipal String clienteEmail) {

        turnoService.registrarTurno(turno, clienteEmail);
        return ResponseEntity.ok().body("Se reserv├│ el turno correctamente");
    }

    /**
     * Confirma un turno pendiente con pago presencial en la sucursal. No usa
     * Mercado Pago ni registra cobros: solo confirma la reserva si la sucursal
     * habilitó la modalidad y el turno sigue vigente.
     *
     * @param turnoId      turno a confirmar
     * @param clienteEmail email del cliente autenticado
     * @return confirmación de la reserva
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @PostMapping("/{turnoId}/confirmar-pago-local")
    public ResponseEntity<?> confirmarPagoEnLocal(@PathVariable("turnoId") Integer turnoId,
                                                  @AuthenticationPrincipal String clienteEmail) {

        turnoService.confirmarPagoEnLocal(turnoId, clienteEmail);
        return ResponseEntity.ok().body("El turno se confirmó para pagar en la sucursal");
    }


    /**
     * Devuelve los horarios libres de cada día de la ventana de reservas para el
     * empleado y el servicio indicados. Con cliente autenticado se descartan
     * además los horarios que no respetan la separación de 30 minutos entre turnos.
     *
     * @param empleadoId    empleado cuya agenda se consulta
     * @param servicioId    servicio cuya duración define el fin de cada slot
     * @param clienteEmail  email del cliente, o el principal anónimo de Spring
     * @return lista de fechas con sus horarios de inicio disponibles
     */
    @GetMapping("/disponibilidad/empleado/{empleadoId}/servicio/{servicioId}")
    public ResponseEntity<?> verDisponibilidad(@PathVariable("empleadoId") Integer empleadoId,
                                               @PathVariable("servicioId") Integer servicioId,
                                               @AuthenticationPrincipal String clienteEmail) {

        return ResponseEntity.ok().body(
                turnoService.verDisponibilidad(empleadoId, servicioId, clienteEmail));
    }


    /**
     * Cancela un turno del usuario autenticado. El empleador conserva la regla
     * existente (sólo CONFIRMADO de su sucursal); el cliente sólo puede cancelar
     * sus propios turnos PENDIENTE sin límite de anticipación y sus turnos
     * CONFIRMADO con al menos 6 horas. El servicio distingue ambos casos y
     * comparte el mismo efecto.
     *
     * @param turnoId   turno a cancelar
     * @param userEmail email del empleador o del cliente que solicita la cancelación
     * @return confirmación de la cancelación
     */
    @PreAuthorize("hasAnyRole('EMPLEADOR','CLIENTE')")
    @DeleteMapping("/cancelar/{turnoId}")
    public ResponseEntity<?> cancelarTurno(@PathVariable("turnoId") Integer turnoId,
                                           @AuthenticationPrincipal String userEmail) {

        turnoService.cancelarTurno(turnoId, userEmail);
        return ResponseEntity.ok().body("Se cancel├│ el turno correctamente");
    }


    /**
     * Pasa a REALIZADO un turno CONFIRMADO cuya hora de fin estimada ya pasó.
     * Puede hacerlo cualquier miembro de la sucursal, no solo el empleado asignado.
     *
     * @param turnoId   turno a finalizar
     * @param userEmail email del miembro de la sucursal
     * @return confirmación de la finalización
     */
    @PreAuthorize("hasAnyRole('EMPLEADOR','EMPLEADO')")
    @PatchMapping("/finalizar/{turnoId}")
    public ResponseEntity<?> finalizarTurno(@PathVariable("turnoId") Integer turnoId,
                                            @AuthenticationPrincipal String userEmail) {

        turnoService.finalizarTurno(turnoId, userEmail);
        return ResponseEntity.ok().body("Se finaliz├│ el turno correctamente");
    }


    /**
     * Primeros 10 turnos del historial de la sucursal en el estado indicado,
     * ordenados por fecha y id descendente.
     *
     * @param sucursalId     sucursal consultada
     * @param estadoTurno    estado exacto a filtrar
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @return resúmenes de turnos de la primera página
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/de-sucursal/{sucursalId}")
    public ResponseEntity<?> listarTurnosPorSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(turnoService.listarTurnosPorSucursal(
                sucursalId, empleadorEmail, estadoTurno));
    }

    /**
     * Historial paginado de la sucursal: 10 turnos por página en el estado indicado,
     * con el total calculado en la base con el mismo filtro.
     *
     * @param sucursalId     sucursal consultada
     * @param estadoTurno    estado exacto a filtrar
     * @param page           número de página, 0 por defecto
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @return página de resúmenes con el total de turnos del estado
     */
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

    /**
     * Agenda de un día de la sucursal: turnos en el estado indicado, agrupables
     * por empleado y sin las reservas superpuestas por una más reciente.
     *
     * @param sucursalId     sucursal consultada
     * @param fecha          día de la agenda
     * @param estadoTurno    estado exacto a filtrar
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @return turnos visibles del día
     */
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

    /**
     * Fechas del rango con turnos que puedan mostrarse en la agenda. Con el
     * alcance ACTUALES (por defecto) el servicio exige que el empleado asignado
     * siga activo y trabaje ese día de la semana; con PASADOS devuelve los días
     * con turnos de personas que ya no tienen un vínculo vigente con la sucursal.
     *
     * @param sucursalId     sucursal consultada
     * @param desde          primer día del rango (inclusive)
     * @param hasta          último día del rango (inclusive)
     * @param estadoTurno    estado exacto a filtrar
     * @param empleados      alcance de empleados: ACTUALES o PASADOS
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @return fechas ordenadas con agenda no vacía
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/de-sucursal/{sucursalId}/agenda-dias")
    public ResponseEntity<?> listarDiasAgendaSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam("desde") java.time.LocalDate desde,
            @RequestParam("hasta") java.time.LocalDate hasta,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno,
            @RequestParam(value = "empleados", required = false, defaultValue = "ACTUALES")
            FiltroEmpleadosAgenda empleados,
            @AuthenticationPrincipal String empleadorEmail) {
        return ResponseEntity.ok().body(turnoService.listarDiasConTurnoSucursal(
                sucursalId, empleadorEmail, desde, hasta, estadoTurno, empleados));
    }

    /**
     * Agenda de un día junto con los empleados que trabajan ese día, para
     * renderizar una columna por empleado aunque no tenga turnos asignados. Con
     * el alcance PASADOS las columnas se construyen a partir de los empleados que
     * ya no pertenecen de forma vigente a la sucursal.
     *
     * @param sucursalId     sucursal consultada
     * @param fecha          día de la agenda
     * @param estadoTurno    estado exacto a filtrar
     * @param empleados      alcance de empleados: ACTUALES o PASADOS
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @return empleados con columna propia y turnos visibles del día
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/de-sucursal/{sucursalId}/agenda-dia-empleados")
    public ResponseEntity<?> listarAgendaSucursalDiaEmpleados(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam("fecha") java.time.LocalDate fecha,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno,
            @RequestParam(value = "empleados", required = false, defaultValue = "ACTUALES")
            FiltroEmpleadosAgenda empleados,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(turnoService.listarAgendaSucursalDiaEmpleados(
                sucursalId, empleadorEmail, fecha, estadoTurno, empleados));
    }


    /**
     * Primeros 10 turnos asignados al empleado autenticado en la sucursal, en el
     * estado indicado y ordenados por fecha y id descendente.
     *
     * @param sucursalId    sucursal consultada
     * @param estadoTurno   estado exacto a filtrar
     * @param empleadoEmail email del empleado autenticado
     * @return resúmenes de turnos de la primera página
     */
    @PreAuthorize("hasRole('EMPLEADO')")
    @GetMapping("/de-sucursal/{sucursalId}/propios")
    public ResponseEntity<?> listarTurnosPropiosDeSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam EstadoTurno estadoTurno,
            @AuthenticationPrincipal String empleadoEmail) {

        return ResponseEntity.ok().body(turnoService.listarTurnosPropiosPorSucursal(
                sucursalId, empleadoEmail, estadoTurno));
    }

    /**
     * Turnos asignados paginados: 10 por página, con el mismo filtro de sucursal
     * y estado y el total calculado en la base.
     *
     * @param sucursalId    sucursal consultada
     * @param estadoTurno   estado exacto a filtrar
     * @param page          número de página, 0 por defecto
     * @param empleadoEmail email del empleado autenticado
     * @return página de resúmenes con el total de turnos asignados
     */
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

    /**
     * Agenda del día para los turnos asignados al empleado en la sucursal, sin
     * las reservas superpuestas por una más reciente.
     *
     * @param sucursalId    sucursal consultada
     * @param fecha         día de la agenda
     * @param estadoTurno   estado exacto a filtrar
     * @param empleadoEmail email del empleado autenticado
     * @return turnos visibles del día
     */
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

    /**
     * Fechas del rango con turnos asignados al empleado en esa sucursal y estado.
     *
     * @param sucursalId    sucursal consultada
     * @param desde         primer día del rango (inclusive)
     * @param hasta         último día del rango (inclusive)
     * @param estadoTurno   estado exacto a filtrar
     * @param empleadoEmail email del empleado autenticado
     * @return fechas ordenadas con turnos del empleado
     */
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


    /**
     * Detalle del turno para el empleador de la sucursal o el empleado asignado,
     * con el estado actual de empleado y sucursal aunque estén dados de baja.
     *
     * @param turnoId   turno consultado
     * @param userEmail email del empleador o del empleado asignado
     * @return detalle del turno con datos históricos de la sucursal
     */
    @PreAuthorize("hasAnyRole('EMPLEADOR','EMPLEADO')")
    @GetMapping("/de-sucursal/detalles/{turnoId}")
    public ResponseEntity<?> verDetallesTurnosPorSucursal(
            @PathVariable("turnoId") Integer turnoId,
            @AuthenticationPrincipal String userEmail) {

        return ResponseEntity.ok().body(turnoService.verDetalleTurnoPorSucursal(
                turnoId, userEmail));
    }


    /**
     * Primeros 10 turnos del cliente autenticado, sin filtro de estado y ordenados
     * por fecha y id descendente.
     *
     * @param clienteEmail email del cliente autenticado
     * @return resúmenes de la primera página
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propios")
    public ResponseEntity<?> listarTurnosPropios(@AuthenticationPrincipal String clienteEmail) {

        return ResponseEntity.ok().body(turnoService.listarTurnosPorCliente(clienteEmail));
    }

    /**
     * Turnos del cliente paginados: 10 por página, con filtro de estado opcional
     * y el total calculado con ese mismo filtro.
     *
     * @param clienteEmail email del cliente autenticado
     * @param page         número de página, 0 por defecto
     * @param estadoTurno  estado a filtrar, o null para todos
     * @return página de resúmenes con el total coherente con el filtro
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propios/paginado")
    public ResponseEntity<?> listarTurnosPropiosPaginados(
            @AuthenticationPrincipal String clienteEmail,
            @RequestParam(name = "page", defaultValue = "0") String page,
            @RequestParam(name = "estadoTurno", required = false) EstadoTurno estadoTurno) {

        return ResponseEntity.ok().body(
                turnoService.listarTurnosPorClientePaginado(clienteEmail, estadoTurno, page));
    }

    /**
     * Agenda del día del cliente: turnos en el estado indicado, consultados por
     * rango de fecha y sin las reservas superpuestas por una más reciente.
     *
     * @param clienteEmail email del cliente autenticado
     * @param fecha        día de la agenda
     * @param estadoTurno  estado exacto a filtrar
     * @return turnos visibles del día
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping("/propios/agenda-dia")
    public ResponseEntity<?> listarAgendaPropiaDia(
            @AuthenticationPrincipal String clienteEmail,
            @RequestParam("fecha") java.time.LocalDate fecha,
            @RequestParam("estadoTurno") EstadoTurno estadoTurno) {

        return ResponseEntity.ok().body(
                turnoService.listarAgendaClientePorDia(clienteEmail, fecha, estadoTurno));
    }

    /**
     * Fechas del rango con turnos del cliente en el estado indicado.
     *
     * @param clienteEmail email del cliente autenticado
     * @param desde        primer día del rango (inclusive)
     * @param hasta        último día del rango (inclusive)
     * @param estadoTurno  estado exacto a filtrar
     * @return fechas ordenadas con turnos del cliente
     */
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


    /**
     * Detalle de un turno del cliente autenticado, con el plazo de pago que le
     * corresponde según la fecha de la reserva.
     *
     * @param turnoId      turno consultado
     * @param clienteEmail email del cliente propietario del turno
     * @return detalle del turno con datos actuales del empleado y de la sucursal
     */
    @PreAuthorize("hasAnyRole('CLIENTE')")
    @GetMapping("/propios/detalles/{turnoId}")
    public ResponseEntity<?> verDetallesTurnosPropios(
            @PathVariable("turnoId") Integer turnoId,
            @AuthenticationPrincipal String clienteEmail) {

        return ResponseEntity.ok().body(turnoService.verDetalleTurnoPropio(
                clienteEmail, turnoId));
    }


    /**
     * Publica la reseña del cliente en un turno REALIZADO que todavía no tiene
     * reseña; el evento avisa al empleado asignado.
     *
     * @param turnoId      turno realizado que se reseña
     * @param resenia      puntuación y comentario validados
     * @param clienteEmail email del cliente propietario del turno
     * @return confirmación de la reseña guardada
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @PostMapping("/{turnoId}/resenia")
    public ResponseEntity<?> reseniarTurnoPropio(@PathVariable("turnoId") Integer turnoId,
                                                 @Valid @RequestBody ReseniaCrearDTO resenia,
                                                 @AuthenticationPrincipal String clienteEmail) {

        turnoService.reseniarTurno(turnoId, resenia, clienteEmail);
        return ResponseEntity.ok().body("Rese├▒a guardada correctamente");
    }

}




