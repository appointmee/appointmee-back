package com.gg.turnlook.features.turno;

import com.gg.turnlook.auth.BloqueoUsuario;
import com.gg.turnlook.common.dto.PaginaDTO;
import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.util.PaginacionUtil;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.resenia.Resenia;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.resenia.dto.ReseniaCrearDTO;
import com.gg.turnlook.features.resenia.dto.ReseniaResponseDTO;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.servicio.dto.ServicioTurnoResponseDTO;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.turno.dto.AgendaSucursalDiaDTO;
import com.gg.turnlook.features.turno.dto.DisponibilidadDTO;
import com.gg.turnlook.features.turno.dto.EmpleadoAgendaDTO;
import com.gg.turnlook.features.turno.dto.SucursalTurnoResponseDTO;
import com.gg.turnlook.features.turno.dto.TurnoAgendaDTO;
import com.gg.turnlook.features.turno.dto.TurnoClienteResponseDTO;
import com.gg.turnlook.features.turno.dto.TurnoCrearDTO;
import com.gg.turnlook.features.turno.dto.TurnoDisponibilidadDTO;
import com.gg.turnlook.features.turno.dto.TurnoMiniDTO;
import com.gg.turnlook.features.turno.dto.TurnoResponseDTO;
import com.gg.turnlook.features.usuario.FotoPerfilUsuario;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.dto.UsuarioMiniDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioResponseDTO;
import com.gg.turnlook.features.usuario.rol.ERol;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;





/**
 * Reglas de reserva, disponibilidad, transiciones de estado y consultas de turnos.
 *
 * <p>Centraliza la validación de horarios, días laborables, cierres excepcionales y
 * solapes; coordina los cambios de estado con los pagos y las notificaciones, y
 * construye los listados y agendas aplicando el filtro de turnos superpuestos.
 * Las notificaciones se emiten después de persistir y no alteran el resultado de
 * la operación si fallan.</p>
 */
@Service
public class TurnoService {


    // Los listados simples entregan solo la primera página; la navegación completa usa los paginados.
    private static final int LIMITE_TURNOS_CLIENTE = PaginacionUtil.TAMANO_PAGINA;
    private static final int LIMITE_TURNOS_SUCURSAL = PaginacionUtil.TAMANO_PAGINA;

    // Ventana de reservas: 70 días desde hoy, con slots cada 30 minutos desde la apertura.
    private static final int DIAS_DISPONIBILIDAD = 70;
    private static final int INTERVALO_MINUTOS = 30;
    // Un turno del cliente bloquea 30 minutos a cada lado de su intervalo.
    private static final int MINUTOS_SEPARACION_CLIENTE = 30;
    // Los turnos CONFIRMADO del cliente exigen 6 horas o más; PENDIENTE no tiene límite.
    static final int HORAS_MINIMAS_CANCELACION_CLIENTE = 6;
    // Estados que el cliente puede cancelar; los cerrados se conservan como histórico.
    private static final List<EstadoTurno> ESTADOS_CANCELABLES_CLIENTE =
            List.of(EstadoTurno.PENDIENTE, EstadoTurno.CONFIRMADO);
    // CANCELADO y PAGO_RECHAZADO liberan la agenda; solo estos estados ocupan al cliente.
    private static final List<EstadoTurno> ESTADOS_BLOQUEANTES_CLIENTE =
            List.of(EstadoTurno.PENDIENTE, EstadoTurno.CONFIRMADO);


    private final TurnoRepository turnoRepo;
    private final UsuarioService usuarioService;
    private final ServicioService servicioService;
    private final SucursalService sucursalService;
    private final ReseniaService reseniaService;
    private final NotificacionEventosService notificacionEventosService;
    private final EmpleadoDiasLaborablesService diasLaborablesService;
    private final CierreExcepcionalService cierreExcepcionalService;
    private final BloqueoUsuario bloqueoUsuario;
    private final UsuarioRepository usuarioRepository;

    public TurnoService(TurnoRepository turnoRepo, UsuarioService usuarioService, ServicioService servicioService, SucursalService sucursalService, ReseniaService reseniaService, NotificacionEventosService notificacionEventosService, EmpleadoDiasLaborablesService diasLaborablesService, CierreExcepcionalService cierreExcepcionalService, BloqueoUsuario bloqueoUsuario, UsuarioRepository usuarioRepository) {
        this.turnoRepo = turnoRepo;
        this.usuarioService = usuarioService;
        this.servicioService = servicioService;
        this.sucursalService = sucursalService;
        this.reseniaService = reseniaService;
        this.notificacionEventosService = notificacionEventosService;
        this.diasLaborablesService = diasLaborablesService;
        this.cierreExcepcionalService = cierreExcepcionalService;
        this.bloqueoUsuario = bloqueoUsuario;
        this.usuarioRepository = usuarioRepository;
    }


    /**
     * Reserva un turno en estado PENDIENTE para el cliente autenticado.
     *
     * <p>Comprueba sucesivamente que la fecha sea futura, que el empleado no sea el
     * propio cliente, que ambos usuarios existan y el cliente esté disponible, la
     * ventana de 70 días, el horario de apertura, el rol y la pertenencia del
     * empleado, su habilitación para el servicio, los días de apertura, la
     * separación mínima del cliente, los cierres excepcionales, los días laborables
     * y la ausencia de solapes con los turnos del empleado ese día.</p>
     *
     * @param turno        servicio, empleado e inicio deseados
     * @param clienteEmail email del cliente autenticado
     * @throws BadRequestException  si la fecha, el horario o las condiciones del empleado o la sucursal no son válidas
     * @throws UnauthorizedException si el cliente no está disponible para reservar
     * @throws ConflictException    si el cliente se reserva a sí mismo o el horario ya está ocupado
     * @throws NotFoundException    si no existe el cliente, el empleado o el servicio indicados
     */
    @Transactional
    public void registrarTurno(TurnoCrearDTO turno, String clienteEmail) {

        if (!turno.getFechaHora().isAfter(LocalDateTime.now())) {
            throw new BadRequestException("La fecha del turno no puede haber pasado");
        }

        Usuario empleado = usuarioService.listarUsuarioPorIdConRoles(turno.getEmpleadoId());

        if (empleado.getEmail().equals(clienteEmail)) {
            throw new ConflictException("No podes reservar un turno siendo vos el empleado");
        }

        Usuario cliente = usuarioService.listarUsuarioPorEmail(clienteEmail);
        bloqueoUsuario.bloquear(cliente.getId());

        Servicio servicio = servicioService.listarServicioPorId(turno.getServicioId());

        validarHorarioReserva(turno.getFechaHora(), servicio);

        if (empleado.getRoles().stream().noneMatch(r -> r.getRol() == ERol.EMPLEADO ||
                r.getRol() == ERol.EMPLEADOR)) {
            throw new BadRequestException("El usuario elegido no puede atender turnos");
        }

        if (!sucursalService.enSucursal(empleado.getEmail(), servicio.getSucursal())) {
            throw new BadRequestException("El empleado elegido no pertenece a esa sucursal");
        }

        if (!servicioService.empleadoHabilitadoParaServicio(servicio.getId(), empleado.getId())) {
            throw new BadRequestException("El empleado no está habilitado para atender este servicio");
        }

        if (!servicio.getSucursal().abreElDia(turno.getFechaHora().toLocalDate().getDayOfWeek())) {
            throw new BadRequestException("La sucursal no abre ese dia");
        }

        validarSeparacionMinimaCliente(cliente.getId(), turno.getFechaHora(), servicio.getDuracion(), null);

        // El cierre excepcional prevalece sobre apertura, dias laborables y
        // asignaciones: ni una llamada directa al backend puede crear el turno.
        if (cierreExcepcionalService.estaCerrado(servicio.getSucursal().getId(),
                turno.getFechaHora().toLocalDate())) {
            throw new BadRequestException("La sucursal esta cerrada esa fecha");
        }

        // La asignacion al servicio (SCRUM-373) y los dias laborables son dos
        // condiciones independientes: ambas se exigen solo para reservas nuevas.
        if (!diasLaborablesService.trabajaElDia(servicio.getSucursal().getId(),
                empleado.getId(), turno.getFechaHora().toLocalDate().getDayOfWeek())) {
            throw new BadRequestException("El empleado no trabaja ese dia");
        }

        LocalDate dia = turno.getFechaHora().toLocalDate();
        List<TurnoDisponibilidadDTO> turnosDia = turnoRepo.findDisponibilidadPorEmpleado(
                empleado, dia.atStartOfDay(), dia.atTime(LocalTime.MAX),
                List.of(EstadoTurno.CANCELADO, EstadoTurno.PAGO_RECHAZADO));

        if (!estaDisponible(turno.getFechaHora(), servicio.getDuracion(), turnosDia)) {
            throw new ConflictException("Ya hay un turno registrado en ese horario");
        }

        Turno turnoFinal = new Turno(turno.getFechaHora(), cliente, empleado, servicio);
        turnoFinal.setEstado(EstadoTurno.PENDIENTE);
        turnoFinal.setFechaModificacionEstado(LocalDateTime.now());

        turnoRepo.save(turnoFinal);
        // No se notifica la creación de turnos en estado PENDIENTE.
    }


    /**
     * Verifica que el inicio esté dentro de la ventana de 70 días, que el servicio
     * termine antes del cierre de la sucursal y que el slot esté alineado con la
     * hora de apertura en pasos de 30 minutos, sin segundos ni nanosegundos.
     *
     * @param fechaHora inicio solicitado
     * @param servicio  servicio que determina la duración y la sucursal
     * @throws BadRequestException si el rango, el horario o la alineación no son válidos
     */
    private void validarHorarioReserva(LocalDateTime fechaHora, Servicio servicio) {

        if (fechaHora.toLocalDate().isAfter(LocalDate.now().plusDays(DIAS_DISPONIBILIDAD - 1))) {
            throw new BadRequestException("Solo se pueden reservar turnos dentro de los próximos "
                    + DIAS_DISPONIBILIDAD + " días");
        }

        Sucursal sucursal = servicio.getSucursal();
        LocalTime inicio = fechaHora.toLocalTime();
        LocalTime fin = inicio.plusMinutes(servicio.getDuracion());

        // fin.isBefore(inicio) detecta que plusMinutes desbordó LocalTime.MAX (medianoche).
        if (inicio.isBefore(sucursal.getHoraApertura())
                || fin.isAfter(sucursal.getHoraCierre())
                || fin.isBefore(inicio)) {
            throw new BadRequestException("El horario está fuera del horario de la sucursal");
        }

        long minutosDesdeApertura = ChronoUnit.MINUTES.between(
                sucursal.getHoraApertura(), inicio);

        if (minutosDesdeApertura % INTERVALO_MINUTOS != 0
                || inicio.getSecond() != 0
                || inicio.getNano() != 0) {
            throw new BadRequestException("El horario no es válido para reservar");
        }
    }


    /**
     * Calcula la disponibilidad sin aplicar la separación mínima entre turnos del
     * mismo cliente, para el caso de consultas sin identidad de cliente.
     *
     * @param empleadoId empleado cuya agenda se consulta
     * @param servicioId servicio cuya duración define el fin de cada slot
     * @return fechas de la ventana con sus horarios libres
     */
    public List<DisponibilidadDTO> verDisponibilidad(Integer empleadoId, Integer servicioId) {
        return verDisponibilidad(empleadoId, servicioId, null);
    }

    /**
     * Calcula los horarios libres de los próximos 70 días para un empleado y un
     * servicio. Descarta cierres excepcionales, días en que la sucursal no abre o
     * el empleado no trabaja, horarios ya pasados y franjas que se solapan con
     * turnos vigentes del empleado. Con cliente autenticado exige además 30 minutos
     * libres a cada lado de sus propios turnos pendientes o confirmados.
     *
     * @param empleadoId   empleado cuya agenda se consulta
     * @param servicioId   servicio cuya duración define el fin de cada slot
     * @param clienteEmail email del cliente, o null/anónimo para omitir su separación mínima
     * @return fechas ordenadas con los horarios de inicio disponibles
     * @throws BadRequestException si el empleado no pertenece a la sucursal o no está habilitado para el servicio
     */
    public List<DisponibilidadDTO> verDisponibilidad(Integer empleadoId, Integer servicioId, String clienteEmail) {

        Usuario empleado = usuarioService.listarUsuarioPorId(empleadoId);
        Servicio servicio = servicioService.listarServicioPorId(servicioId);
        Sucursal sucursal = servicio.getSucursal();

        if (!sucursalService.enSucursal(empleado.getEmail(), sucursal)) {
            throw new BadRequestException("El empleado no pertenece a la sucursal");
        }

        if (!servicioService.empleadoHabilitadoParaServicio(servicio.getId(), empleado.getId())) {
            throw new BadRequestException("El empleado no está habilitado para atender este servicio");
        }

        Set<DayOfWeek> diasLaborables =
                diasLaborablesService.diasLaborables(sucursal.getId(), empleado.getId());

        LocalDate hoy = LocalDate.now();
        LocalDateTime ahora = LocalDateTime.now();
        Set<LocalDate> cierres = cierreExcepcionalService.fechasCerradas(
                sucursal.getId(), hoy, hoy.plusDays(DIAS_DISPONIBILIDAD - 1));

        LocalDateTime desde = hoy.atStartOfDay();
        LocalDateTime hasta = hoy.plusDays(DIAS_DISPONIBILIDAD - 1).atTime(LocalTime.MAX);
        List<TurnoDisponibilidadDTO> turnos = turnoRepo.findDisponibilidadPorEmpleado(
                empleado, desde, hasta,
                List.of(EstadoTurno.CANCELADO, EstadoTurno.PAGO_RECHAZADO));
        Map<LocalDate, List<TurnoDisponibilidadDTO>> turnosPorDia = turnos.stream()
                .collect(Collectors.groupingBy(t -> t.getFechaHora().toLocalDate()));

        List<TurnoDisponibilidadDTO> turnosBloqueantesCliente =
                listarTurnosBloqueantesCliente(clienteEmail);

        Map<LocalDate, List<LocalTime>> disponibilidad = new LinkedHashMap<>();
        for (int i = 0; i < DIAS_DISPONIBILIDAD; i++) {
            LocalDate dia = hoy.plusDays(i);

            // Sin horarios si hay cierre excepcional, la sucursal no abre ese
            // dia o el empleado no trabaja: la primera regla prevalece.
            if (cierres.contains(dia)
                    || !sucursal.abreElDia(dia.getDayOfWeek())
                    || !diasLaborables.contains(dia.getDayOfWeek())) {
                disponibilidad.put(dia, Collections.emptyList());
                continue;
            }

            List<TurnoDisponibilidadDTO> turnosDia = turnosPorDia.getOrDefault(
                    dia, Collections.emptyList());
            List<LocalTime> horariosDisponibles = new ArrayList<>();
            LocalTime apertura = sucursal.getHoraApertura();

            while (!apertura.plusMinutes(servicio.getDuracion()).isAfter(sucursal.getHoraCierre())) {

                LocalDateTime inicioNuevo = LocalDateTime.of(dia, apertura);

                if (inicioNuevo.isBefore(ahora)) {
                    apertura = apertura.plusMinutes(INTERVALO_MINUTOS);
                    continue;
                }

                boolean disponible = estaDisponible(inicioNuevo, servicio.getDuracion(), turnosDia);
                if (disponible && !turnosBloqueantesCliente.isEmpty()) {
                    disponible = respetaSeparacionMinimaCliente(turnosBloqueantesCliente, inicioNuevo, inicioNuevo.plusMinutes(servicio.getDuracion()));
                }
                if (disponible) {
                    horariosDisponibles.add(apertura);
                }

                apertura = apertura.plusMinutes(INTERVALO_MINUTOS);
            }
            disponibilidad.put(dia, horariosDisponibles);
        }

        return disponibilidad.entrySet()
                .stream().map(entry -> new DisponibilidadDTO(
                        entry.getKey(), entry.getValue())).toList();
    }


    /**
     * Comprueba solapes usando intervalos semiabiertos: un turno que empieza justo
     * cuando termina el nuevo no bloquea, y viceversa. Solo recibe los turnos del
     * mismo día, ya filtrados por estado en la consulta.
     *
     * @param inicioNuevo       inicio del horario que se quiere reservar
     * @param duracionServicio  duración en minutos del servicio solicitado
     * @param turnosDia         intervalos ocupados del empleado en ese día
     * @return true si el intervalo nuevo no intersecta ninguno de los existentes
     */
    private boolean estaDisponible(LocalDateTime inicioNuevo, Integer duracionServicio,
                                   List<TurnoDisponibilidadDTO> turnosDia) {

        LocalDateTime finNuevo = inicioNuevo.plusMinutes(duracionServicio);

        for (TurnoDisponibilidadDTO t : turnosDia) {
            LocalDateTime inicioExistente = t.getFechaHora();
            LocalDateTime finExistente = inicioExistente.plusMinutes(t.getDuracionServicio());

            if (inicioNuevo.isBefore(finExistente) && finNuevo.isAfter(inicioExistente)) {
                return false;
            }
        }

        return true;
    }


    /**
     * Cancela un turno para el empleador de la sucursal o para el cliente titular.
     *
     * <p>El empleador conserva la regla existente: sólo puede cancelar turnos
     * CONFIRMADO de su sucursal, sin restricción de anticipación. El cliente sólo
     * puede cancelar sus propios turnos PENDIENTE o CONFIRMADO. Los turnos
     * PENDIENTE no tienen límite de anticipación; los CONFIRMADO requieren al
     * menos {@value #HORAS_MINIMAS_CANCELACION_CLIENTE} horas para el inicio. La
     * validación temporal usa la fecha y hora del servidor. Ambos caminos comparten
     * la misma transición de estado, persistencia y notificación; no se generan
     * reembolsos ni movimientos de pago.</p>
     *
     * @param turnoId   turno a cancelar
     * @param userEmail email del empleador propietario o del cliente titular
     * @throws ForbiddenException si el llamador no es el empleador ni el cliente del turno
     * @throws ConflictException  si el turno no cumple el estado o la anticipación requeridos
     * @throws NotFoundException  si el turno no existe
     */
    @Transactional
    public void cancelarTurno(Integer turnoId, String userEmail) {

        Turno turno = listarTurnoPorId(turnoId);

        String empleadorEmail = turno.getServicio().getSucursal().getEmpleador().getEmail();
        if (empleadorEmail.equals(userEmail)) {
            // Regla vigente del empleador: solo CONFIRMADO y sin límite de tiempo.
            if (turno.getEstado() != EstadoTurno.CONFIRMADO) {
                throw new ConflictException("El turno no está confirmado");
            }
        } else if (turno.getCliente() != null
                && turno.getCliente().getEmail().equals(userEmail)) {
            validarCancelacionCliente(turno);
        } else {
            throw new ForbiddenException("No tenes permisos");
        }

        aplicarCancelacion(turno);
    }

    /**
     * Valida las condiciones exclusivas del cliente. Los turnos PENDIENTE pueden
     * cancelarse sin restricción temporal; los CONFIRMADO exigen al menos seis
     * horas de anticipación medidas contra el reloj real del servidor.
     *
     * @param turno turno del cliente autenticado
     * @throws ConflictException si el estado no es cancelable o falta anticipación
     */
    private void validarCancelacionCliente(Turno turno) {
        if (!ESTADOS_CANCELABLES_CLIENTE.contains(turno.getEstado())) {
            throw new ConflictException("El turno no se puede cancelar en su estado actual");
        }

        // La regla de 6 horas sólo aplica a los turnos ya confirmados.
        if (turno.getEstado() == EstadoTurno.PENDIENTE) {
            return;
        }

        if (LocalDateTime.now().plusHours(HORAS_MINIMAS_CANCELACION_CLIENTE)
                .isAfter(turno.getFechaHora())) {
            throw new ConflictException(
                    "No podés cancelar este turno porque faltan menos de 6 horas para su inicio");
        }
    }

    /**
     * Aplica la transición común de cancelación y emite la notificación existente.
     * La agenda libera el horario porque las consultas excluyen CANCELADO.
     *
     * @param turno turno validado que pasa a CANCELADO
     */
    private void aplicarCancelacion(Turno turno) {
        EstadoTurno estadoAnterior = turno.getEstado();
        turno.setEstado(EstadoTurno.CANCELADO);
        turno.setFechaModificacionEstado(LocalDateTime.now());
        turnoRepo.save(turno);

        notificacionEventosService.turnoCambioEstado(turno, estadoAnterior);
    }


    /**
     * Pasa a REALIZADO un turno CONFIRMADO cuya hora de fin estimada ya pasó.
     * Basta con pertenecer a la sucursal; no hace falta ser el empleado asignado.
     *
     * @param turnoId   turno a finalizar
     * @param userEmail email del miembro de la sucursal que finaliza
     * @throws ForbiddenException si el usuario no pertenece a la sucursal
     * @throws ConflictException  si el turno no está CONFIRMADO o aún no finalizó
     * @throws NotFoundException  si el turno no existe
     */
    @Transactional
    public void finalizarTurno(Integer turnoId, String userEmail) {

        Turno turno = listarTurnoPorId(turnoId);

        if (!sucursalService.enSucursal(userEmail, turno.getServicio().getSucursal())) {
            throw new ForbiddenException("No tenes permisos");
        }

        if (turno.getEstado() != EstadoTurno.CONFIRMADO) {
            throw new ConflictException("El turno no está confirmado");
        }

        LocalDateTime finEstimado = turno.getFechaHora()
                .plusMinutes(turno.getServicio().getDuracion());

        if (LocalDateTime.now().isBefore(finEstimado)) {
            throw new ConflictException("El turno no finalizo todavia");
        }

        EstadoTurno estadoAnterior = turno.getEstado();
        turno.setEstado(EstadoTurno.REALIZADO);
        turno.setFechaModificacionEstado(LocalDateTime.now());
        turnoRepo.save(turno);

        notificacionEventosService.turnoCambioEstado(turno, estadoAnterior);
    }


    /**
     * Rechaza por vencimiento del pago los turnos PENDIENTE que superaron su plazo.
     * El conteo parte de la última fecha de cambio de estado, o de la creación si
     * nunca cambió, y dura 10 minutos si el turno es del mismo día local de la
     * reserva y 20 en caso contrario. La consulta previa usa el plazo mínimo; la
     * actualización condicional revalida plazo y estado para no pisar una confirmación
     * de pago ocurrida entre lectura y escritura.
     *
     * @return cantidad de turnos efectivamente rechazados en esta ejecución
     */
    @Transactional
    public int cancelarTurnosPendientesVencidos() {
        LocalDateTime ahora = PlazoPagoTurno.ahora();
        // El plazo mínimo acota la consulta; el plazo exacto se valida por turno.
        LocalDateTime limiteConsulta = ahora.minusMinutes(PlazoPagoTurno.MINUTOS_MISMO_DIA);
        List<Turno> candidatos = turnoRepo.findPendientesVencidos(
                EstadoTurno.PENDIENTE, limiteConsulta);
        int rechazados = 0;
        for (Turno turno : candidatos) {
            int minutos = PlazoPagoTurno.minutos(turno.getFechaHora(), turno.getFechaReserva());
            LocalDateTime limite = ahora.minusMinutes(minutos);
            LocalDateTime inicio = turno.getFechaModificacionEstado() != null
                    ? turno.getFechaModificacionEstado() : turno.getFechaReserva();
            if (inicio == null || inicio.isAfter(limite)) {
                continue;
            }
            int actualizados = turnoRepo.rechazarPendienteVencidoSiEs(
                    turno.getId(), EstadoTurno.PENDIENTE, EstadoTurno.PAGO_RECHAZADO,
                    limite);
            rechazados += actualizados;
            if (actualizados > 0) {
                notificacionEventosService.turnoCambioEstado(
                        turno, EstadoTurno.PENDIENTE, EstadoTurno.PAGO_RECHAZADO);
            }
        }
        return rechazados;
    }

    /**
     * Alias de cancelarTurnosPendientesVencidos() conservado para llamadores heredados.
     *
     * @return cantidad de turnos rechazados por vencimiento del pago
     */
    @Transactional
    public int cancelarTurnosPendientesExpirados() {
        return cancelarTurnosPendientesVencidos();
    }

    /**
     * Alias de cancelarTurnosPendientesVencidos() conservado para llamadores heredados.
     *
     * @return cantidad de turnos rechazados por vencimiento del pago
     */
    @Transactional
    public int cancelarTurnosVencidos() {
        return cancelarTurnosPendientesVencidos();
    }

    /**
     * Alias de cancelarTurnosPendientesVencidos() conservado para llamadores heredados.
     *
     * @return cantidad de turnos rechazados por vencimiento del pago
     */
    @Transactional
    public int procesarTurnosPendientesVencidos() {
        return cancelarTurnosPendientesVencidos();
    }

    /**
     * Primeros 10 turnos del historial de la sucursal en el estado indicado,
     * ordenados por fecha y luego por id descendente.
     *
     * @param sucursalId     sucursal consultada
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @param estadoTurno    estado exacto a filtrar
     * @return resúmenes de la primera página
     * @throws ForbiddenException si el llamador no es el empleador de la sucursal
     */
    public List<TurnoMiniDTO> listarTurnosPorSucursal(
            Integer sucursalId, String empleadorEmail, EstadoTurno estadoTurno) {

        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);

        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        return turnoRepo.findMiniByServicioSucursalIdAndEstado(sucursal.getId(),
                estadoTurno, PageRequest.of(0, LIMITE_TURNOS_SUCURSAL));
    }

    /**
     * Historial paginado de la sucursal: 10 turnos por página en el estado indicado,
     * con el total calculado en la base con el mismo filtro.
     *
     * @param sucursalId     sucursal consultada
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @param estadoTurno    estado exacto a filtrar
     * @param pagina         número de página en texto, validado por PaginacionUtil
     * @return página de resúmenes con su total
     * @throws ForbiddenException si el llamador no es el empleador de la sucursal
     */
    public PaginaDTO<TurnoMiniDTO> listarTurnosPorSucursalPaginado(
            Integer sucursalId, String empleadorEmail, EstadoTurno estadoTurno, String pagina) {

        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);

        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        return pagina(turnoRepo.findPageByServicioSucursalIdAndEstado(
                sucursal.getId(), estadoTurno,
                PageRequest.of(PaginacionUtil.pagina(pagina), PaginacionUtil.TAMANO_PAGINA)));
    }


    /**
     * Primeros 10 turnos asignados al empleado en esa sucursal y estado, ordenados
     * por fecha y luego por id descendente.
     *
     * @param sucursalId    sucursal consultada
     * @param empleadoEmail email del empleado asignado
     * @param estadoTurno   estado exacto a filtrar
     * @return resúmenes de la primera página
     * @throws ForbiddenException si el empleado no pertenece a la sucursal
     */
    public List<TurnoMiniDTO> listarTurnosPropiosPorSucursal(
            Integer sucursalId, String empleadoEmail, EstadoTurno estadoTurno){

        Sucursal  sucursal = sucursalService.listarSucursalPorId(sucursalId);

        if(!sucursalService.enSucursal(empleadoEmail, sucursal)){
            throw new ForbiddenException("No tenes permisos");
        }

        return turnoRepo.findMiniByEmpleadoEmailAndServicioSucursalIdAndEstado(
                empleadoEmail, sucursal.getId(), estadoTurno,
                PageRequest.of(0, LIMITE_TURNOS_SUCURSAL));
    }

    /**
     * Turnos asignados al empleado paginados: 10 por página, con el mismo filtro de
     * sucursal y estado y el total coherente con él.
     *
     * @param sucursalId    sucursal consultada
     * @param empleadoEmail email del empleado asignado
     * @param estadoTurno   estado exacto a filtrar
     * @param pagina        número de página en texto, validado por PaginacionUtil
     * @return página de resúmenes con su total
     * @throws ForbiddenException si el empleado no pertenece a la sucursal
     */
    public PaginaDTO<TurnoMiniDTO> listarTurnosPropiosPorSucursalPaginado(
            Integer sucursalId, String empleadoEmail, EstadoTurno estadoTurno, String pagina) {

        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);

        if (!sucursalService.enSucursal(empleadoEmail, sucursal)) {
            throw new ForbiddenException("No tenes permisos");
        }

        return pagina(turnoRepo.findPageByEmpleadoEmailAndServicioSucursalIdAndEstado(
                empleadoEmail, sucursal.getId(), estadoTurno,
                PageRequest.of(PaginacionUtil.pagina(pagina), PaginacionUtil.TAMANO_PAGINA)));
    }


    /**
     * Detalle del turno para el empleador de la sucursal o el empleado asignado.
     * El empleado asignado conserva el acceso aunque ya no pertenezca a la sucursal,
     * y el DTO informa el estado actual de empleado, pertenencia y sucursal junto
     * con los datos históricos de esta última.
     *
     * @param turnoId   turno consultado
     * @param userEmail email del empleador o del empleado asignado
     * @return detalle del turno con su reseña, si la tiene
     * @throws ForbiddenException si el usuario no está vinculado al turno ni a la sucursal
     * @throws NotFoundException  si el turno no existe
     */
    public TurnoResponseDTO verDetalleTurnoPorSucursal(Integer turnoId, String userEmail) {

        Turno t = listarTurnoPorId(turnoId);

        Sucursal sucursal = t.getServicio().getSucursal();
        boolean esEmpleadoAsignado = t.getEmpleado().getEmail().equals(userEmail);

        // El empleado asignado conserva el acceso a su turno aunque ya no
        // pertenezca a la sucursal: el detalle debe poder informar ese escenario.
        if (!esEmpleadoAsignado && !sucursalService.enSucursal(userEmail, sucursal)) {
            throw new ForbiddenException("No tenes permisos");
        }

        if (!sucursalService.esEmpleadorAca(sucursal, userEmail)
                && !esEmpleadoAsignado) {
            throw new ForbiddenException("Este turno no esta asignado a vos");
        }

        Usuario c = t.getCliente();
        Usuario e = t.getEmpleado();
        Servicio s = t.getServicio();

        UsuarioMiniDTO cliente = new UsuarioMiniDTO(c.getNombre(), c.getApellido());

        UsuarioResponseDTO empleado = new UsuarioResponseDTO(
                e.getId(), e.getNombre(), e.getApellido(), e.getEmail(),
                FotoPerfilUsuario.resolver(e.getFotoPerfil()));

        ServicioTurnoResponseDTO servicio = new ServicioTurnoResponseDTO(
                s.getId(), s.getNombre(), s.getPrecio(), s.getDuracion());

        ReseniaResponseDTO resenia = null;

        if (t.getResenia() != null) {
            Resenia r = t.getResenia();
            resenia = new ReseniaResponseDTO(
                    r.getPuntuacion(), r.getComentario(), r.getFechaResenia());
        }

        return new TurnoResponseDTO(
                t.getId(), t.getFechaReserva(), t.getFechaHora(), t.getEstado(),
                cliente, empleado, servicio, resenia,
                datosSucursal(sucursal), e.isActivo(),
                sucursalService.empleadoPertenece(sucursal.getId(), e.getId()),
                sucursal.isActivo(), c.getEmail().equals(userEmail));
    }


    /**
     * Primeros 10 turnos del cliente, sin filtro de estado y ordenados por fecha
     * y luego por id descendente.
     *
     * @param clienteEmail email del cliente autenticado
     * @return resúmenes de la primera página
     */
    public List<TurnoMiniDTO> listarTurnosPorCliente(String clienteEmail) {

        return turnoRepo.findMiniByClienteEmail(clienteEmail,
                PageRequest.of(0, LIMITE_TURNOS_CLIENTE));
    }

    // Claves de agrupación para el filtro de superposiciones: nunca se comparan
    // turnos de clientes distintos ni de empleados distintos entre sí.
    private static final Function<Turno, Integer> GRUPO_CLIENTE =
            t -> t.getCliente() == null ? null : t.getCliente().getId();
    private static final Function<Turno, Integer> GRUPO_EMPLEADO =
            t -> t.getEmpleado() == null ? null : t.getEmpleado().getId();

    /**
     * Aplica la regla de superposición antes de construir la respuesta: agrupa por
     * cliente o empleado según el contexto y solo después mapea al DTO de agenda.
     * El contrato JSON no cambia: fechaReserva no se expone.
     *
     * @param turnos turnos devueltos por la consulta de agenda
     * @param grupo  clave de agrupación, cliente o empleado
     * @return DTOs de los turnos que siguen siendo visibles, en el orden original
     */
    private List<TurnoAgendaDTO> agendaVisible(
            List<Turno> turnos, Function<Turno, Integer> grupo) {
        return FiltroTurnosSuperpuestos.conservarVisibles(turnos, grupo).stream()
                .map(this::aTurnoAgendaDTO)
                .toList();
    }

    /**
     * @param t turno visible de la agenda
     * @return DTO con duración, estado y nombres de empleado y cliente
     */
    private TurnoAgendaDTO aTurnoAgendaDTO(Turno t) {
        return new TurnoAgendaDTO(
                t.getId(),
                t.getServicio().getNombre(),
                t.getServicio().getDuracion(),
                t.getFechaHora(),
                t.getEstado(),
                t.getEmpleado().getNombre(),
                t.getEmpleado().getApellido(),
                t.getEmpleado().getId(),
                t.getCliente().getNombre(),
                t.getCliente().getApellido());
    }

    /**
     * Turnos del cliente con inicio en el día y estado indicados, dentro del rango
     * [medianoche, medianoche del día siguiente). Resuelve las superposiciones del
     * cliente antes de mapear el DTO de agenda.
     *
     * @param clienteEmail email del cliente autenticado
     * @param fecha        día consultado
     * @param estadoTurno  estado exacto a filtrar
     * @return turnos visibles del día, ordenados por hora
     * @throws BadRequestException si falta la fecha o el estado
     */
    public List<TurnoAgendaDTO> listarAgendaClientePorDia(
            String clienteEmail, java.time.LocalDate fecha, EstadoTurno estadoTurno) {
        if (fecha == null) throw new BadRequestException("La fecha es obligatoria");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        java.time.LocalDateTime desde = fecha.atStartOfDay();
        java.time.LocalDateTime hasta = fecha.plusDays(1).atStartOfDay();
        return agendaVisible(
                turnoRepo.findAgendaClientePorDia(clienteEmail, desde, hasta, estadoTurno),
                GRUPO_CLIENTE);
    }

    /**
     * Fechas del rango inclusivo con al menos un turno del cliente en el estado dado,
     * agrupadas por la fecha de inicio del turno. El rango se convierte a
     * [medianoche de desde, medianoche posterior a hasta) para cubrir el último día.
     *
     * @param clienteEmail email del cliente autenticado
     * @param desde        primer día del rango (inclusive)
     * @param hasta        último día del rango (inclusive)
     * @param estadoTurno  estado exacto a filtrar
     * @return fechas ordenadas de forma ascendente
     * @throws BadRequestException si falta el rango o el estado, o hasta es anterior a desde
     */
    public List<java.time.LocalDate> listarDiasConTurnoCliente(
            String clienteEmail, java.time.LocalDate desde, java.time.LocalDate hasta, EstadoTurno estadoTurno) {
        if (desde == null || hasta == null) throw new BadRequestException("El rango de fechas es obligatorio");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        if (hasta.isBefore(desde)) throw new BadRequestException("Rango de fechas inválido");
        return turnoRepo.findDiasConTurnoCliente(clienteEmail, desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(), estadoTurno);
    }

    /**
     * Turnos asignados al empleado en esa sucursal, con inicio en el día y estado
     * indicados y superposiciones por empleado ya resueltas.
     *
     * @param sucursalId    sucursal del servicio reservado
     * @param empleadoEmail email del empleado autenticado
     * @param fecha         día consultado
     * @param estadoTurno   estado exacto a filtrar
     * @return turnos visibles del día, ordenados por hora
     * @throws BadRequestException si falta la fecha o el estado
     * @throws ForbiddenException  si el empleado no pertenece a la sucursal
     */
    public List<TurnoAgendaDTO> listarAgendaEmpleadoSucursalPorDia(
            Integer sucursalId, String empleadoEmail, java.time.LocalDate fecha, EstadoTurno estadoTurno) {
        if (fecha == null) throw new BadRequestException("La fecha es obligatoria");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.enSucursal(empleadoEmail, sucursal)) {
            throw new ForbiddenException("No tenes permisos");
        }
        java.time.LocalDateTime desde = fecha.atStartOfDay();
        java.time.LocalDateTime hasta = fecha.plusDays(1).atStartOfDay();
        return agendaVisible(
                turnoRepo.findAgendaEmpleadoSucursalPorDia(empleadoEmail, sucursalId, desde, hasta, estadoTurno),
                GRUPO_EMPLEADO);
    }

    /**
     * Fechas con turnos asignados al empleado en la sucursal y estado indicados,
     * agrupadas por día a partir de la fecha de inicio del turno. El extremo superior
     * del rango se convierte a la medianoche posterior a hasta.
     *
     * @param sucursalId    sucursal del servicio reservado
     * @param empleadoEmail email del empleado autenticado
     * @param desde         primer día del rango (inclusive)
     * @param hasta         último día del rango (inclusive)
     * @param estadoTurno   estado exacto a filtrar
     * @return fechas ordenadas de forma ascendente
     * @throws BadRequestException si falta el rango o el estado, o hasta es anterior a desde
     * @throws ForbiddenException  si el empleado no pertenece a la sucursal
     */
    public List<java.time.LocalDate> listarDiasConTurnoEmpleadoSucursal(
            Integer sucursalId, String empleadoEmail, java.time.LocalDate desde, java.time.LocalDate hasta, EstadoTurno estadoTurno) {
        if (desde == null || hasta == null) throw new BadRequestException("El rango de fechas es obligatorio");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        if (hasta.isBefore(desde)) throw new BadRequestException("Rango de fechas inválido");
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.enSucursal(empleadoEmail, sucursal)) {
            throw new ForbiddenException("No tenes permisos");
        }
        return turnoRepo.findDiasConTurnoEmpleadoSucursal(empleadoEmail, sucursalId, desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(), estadoTurno);
    }

    /**
     * Turnos de todos los empleados de la sucursal en el día y estado indicados,
     * ordenados por hora y empleado. Las superposiciones se resuelven dentro de
     * cada empleado antes de construir el DTO.
     *
     * @param sucursalId     sucursal consultada
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @param fecha          día consultado
     * @param estadoTurno    estado exacto a filtrar
     * @return turnos visibles del día
     * @throws BadRequestException si falta la fecha o el estado
     * @throws ForbiddenException  si el llamador no es el empleador de la sucursal
     */
    public List<TurnoAgendaDTO> listarAgendaSucursalPorDia(
            Integer sucursalId, String empleadorEmail, java.time.LocalDate fecha, EstadoTurno estadoTurno) {
        if (fecha == null) throw new BadRequestException("La fecha es obligatoria");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
        java.time.LocalDateTime desde = fecha.atStartOfDay();
        java.time.LocalDateTime hasta = fecha.plusDays(1).atStartOfDay();
        return agendaVisible(
                turnoRepo.findAgendaSucursalPorDia(sucursalId, desde, hasta, estadoTurno),
                GRUPO_EMPLEADO);
    }

    /**
     * Fechas del rango con agenda de sucursal no vacía. Además de los turnos visibles
     * en el estado dado, exige que el empleado asignado siga activo y trabaje ese día
     * de la semana, para no habilitar en el calendario fechas cuya agenda saldría vacía.
     *
     * @param sucursalId     sucursal consultada
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @param desde          primer día del rango (inclusive)
     * @param hasta          último día del rango (inclusive)
     * @param estadoTurno    estado exacto a filtrar
     * @return fechas ordenadas de forma ascendente
     * @throws BadRequestException si falta el rango o el estado, o hasta es anterior a desde
     * @throws ForbiddenException  si el llamador no es el empleador de la sucursal
     */
    public List<java.time.LocalDate> listarDiasConTurnoSucursal(
            Integer sucursalId, String empleadorEmail, java.time.LocalDate desde, java.time.LocalDate hasta, EstadoTurno estadoTurno) {
        return listarDiasConTurnoSucursal(sucursalId, empleadorEmail, desde, hasta, estadoTurno,
                FiltroEmpleadosAgenda.ACTUALES);
    }

    /**
     * Fechas del rango con agenda de sucursal no vacía para el alcance elegido.
     * Con {@link FiltroEmpleadosAgenda#ACTUALES} además de los turnos visibles en
     * el estado dado exige que el empleado asignado siga activo y trabaje ese día
     * de la semana, para no habilitar fechas cuya agenda saldría vacía. Con
     * {@link FiltroEmpleadosAgenda#PASADOS} devuelve los días con turnos de
     * personas que ya no tienen un vínculo vigente con la sucursal, sin depender
     * de días laborables ni de servicios activos.
     *
     * @param sucursalId     sucursal consultada
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @param desde          primer día del rango (inclusive)
     * @param hasta          último día del rango (inclusive)
     * @param estadoTurno    estado exacto a filtrar
     * @param filtroEmpleados empleados actuales o pasados; null equivale a actuales
     * @return fechas ordenadas de forma ascendente
     * @throws BadRequestException si falta el rango o el estado, o hasta es anterior a desde
     * @throws ForbiddenException  si el llamador no es el empleador de la sucursal
     */
    public List<java.time.LocalDate> listarDiasConTurnoSucursal(
            Integer sucursalId, String empleadorEmail, java.time.LocalDate desde, java.time.LocalDate hasta,
            EstadoTurno estadoTurno, FiltroEmpleadosAgenda filtroEmpleados) {
        if (desde == null || hasta == null) throw new BadRequestException("El rango de fechas es obligatorio");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        if (hasta.isBefore(desde)) throw new BadRequestException("Rango de fechas inválido");
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        java.time.LocalDateTime desdeTs = desde.atStartOfDay();
        java.time.LocalDateTime hastaTs = hasta.plusDays(1).atStartOfDay();
        if (filtroEmpleados == FiltroEmpleadosAgenda.PASADOS) {
            return turnoRepo.findDiasConTurnoSucursalPasados(
                    sucursalId, desdeTs, hastaTs, estadoTurno);
        }

        // Debe coincidir con lo que la agenda diaria puede mostrar: solo turnos
        // de empleados activos que trabajan ese día. La proyección evita cargar
        // entidades y relaciones; los días laborables se resuelven una sola vez
        // por día de la semana, no por turno.
        Set<Integer> idsActivos = usuarioRepository.findActivosBySucursalId(sucursalId).stream()
                .map(Usuario::getId)
                .collect(Collectors.toSet());
        Map<DayOfWeek, Set<Integer>> trabajanPorDia = new EnumMap<>(DayOfWeek.class);
        Set<java.time.LocalDate> fechasConTurno = new TreeSet<>();
        for (Object[] fila : turnoRepo.findTurnosActualesParaDias(
                sucursalId, desdeTs, hastaTs, estadoTurno)) {
            java.time.LocalDateTime fechaHora = (java.time.LocalDateTime) fila[0];
            Integer empleadoId = (Integer) fila[1];
            if (fechaHora == null || empleadoId == null || !idsActivos.contains(empleadoId)) continue;
            java.time.LocalDate fecha = fechaHora.toLocalDate();
            DayOfWeek dia = fecha.getDayOfWeek();
            Set<Integer> trabajan = trabajanPorDia.computeIfAbsent(dia,
                    d -> diasLaborablesService.empleadosQueTrabajanElDia(sucursalId, idsActivos, d));
            if (trabajan.contains(empleadoId)) fechasConTurno.add(fecha);
        }
        return new ArrayList<>(fechasConTurno);
    }

    /**
     * Arma la agenda de un día con una columna por empleado activo que trabaja ese
     * día de la semana, aunque no tenga turnos, y los turnos visibles de la sucursal.
     *
     * @param sucursalId     sucursal consultada
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @param fecha          día consultado
     * @param estadoTurno    estado exacto a filtrar
     * @return empleados con columna propia y turnos visibles del día
     * @throws BadRequestException si falta la fecha o el estado
     * @throws ForbiddenException  si el llamador no es el empleador de la sucursal
     */
    public AgendaSucursalDiaDTO listarAgendaSucursalDiaEmpleados(
            Integer sucursalId, String empleadorEmail, java.time.LocalDate fecha, EstadoTurno estadoTurno) {
        return listarAgendaSucursalDiaEmpleados(sucursalId, empleadorEmail, fecha, estadoTurno,
                FiltroEmpleadosAgenda.ACTUALES);
    }

    /**
     * Agenda de un día con una columna por empleado para el alcance elegido.
     *
     * <p>Con {@link FiltroEmpleadosAgenda#ACTUALES} las columnas son los empleados
     * activos de la sucursal que trabajan ese día de la semana, aunque no tengan
     * turnos. Con {@link FiltroEmpleadosAgenda#PASADOS} las columnas se derivan de
     * los turnos visibles del día y solo incluyen a quienes ya no tienen un vínculo
     * vigente con la sucursal: no hay día laborable ni servicio activo que aplicar,
     * porque se trata de historial y la persona puede haberse desvinculado.</p>
     *
     * @param sucursalId     sucursal consultada
     * @param empleadorEmail email del empleador propietario de la sucursal
     * @param fecha          día consultado
     * @param estadoTurno    estado exacto a filtrar
     * @param filtroEmpleados empleados actuales o pasados; null equivale a actuales
     * @return empleados con columna propia y turnos visibles del día
     * @throws BadRequestException si falta la fecha o el estado
     * @throws ForbiddenException  si el llamador no es el empleador de la sucursal
     */
    public AgendaSucursalDiaDTO listarAgendaSucursalDiaEmpleados(
            Integer sucursalId, String empleadorEmail, java.time.LocalDate fecha, EstadoTurno estadoTurno,
            FiltroEmpleadosAgenda filtroEmpleados) {
        if (fecha == null) throw new BadRequestException("La fecha es obligatoria");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
        java.time.LocalDateTime desde = fecha.atStartOfDay();
        java.time.LocalDateTime hasta = fecha.plusDays(1).atStartOfDay();
        return agendaSucursalDia(sucursalId, fecha, estadoTurno, filtroEmpleados, desde, hasta);
    }

    /**
     * Construye la agenda diaria de la sucursal para el alcance de empleados dado.
     *
     * @param sucursalId      sucursal consultada
     * @param fecha           día consultado
     * @param estadoTurno     estado exacto a filtrar
     * @param filtroEmpleados alcance de empleados; null equivale a actuales
     * @param desde           medianoche del día (inclusive)
     * @param hasta           medianoche del día siguiente (exclusivo)
     * @return empleados con columna propia y turnos visibles del día
     */
    private AgendaSucursalDiaDTO agendaSucursalDia(
            Integer sucursalId, java.time.LocalDate fecha, EstadoTurno estadoTurno,
            FiltroEmpleadosAgenda filtroEmpleados,
            java.time.LocalDateTime desde, java.time.LocalDateTime hasta) {
        if (filtroEmpleados == FiltroEmpleadosAgenda.PASADOS) {
            List<TurnoAgendaDTO> turnos = agendaVisible(
                    turnoRepo.findAgendaSucursalPorDiaPasados(sucursalId, desde, hasta, estadoTurno),
                    GRUPO_EMPLEADO);
            // Una columna por empleado pasado presente en los turnos visibles del
            // día, sin repetir y conservando el orden en que aparecen.
            Map<Integer, EmpleadoAgendaDTO> columnas = new LinkedHashMap<>();
            for (TurnoAgendaDTO turno : turnos) {
                columnas.computeIfAbsent(turno.getEmpleadoId(), id -> new EmpleadoAgendaDTO(
                        id, turno.getEmpleadoNombre(), turno.getEmpleadoApellido(), null));
            }
            return new AgendaSucursalDiaDTO(new ArrayList<>(columnas.values()), turnos);
        }

        List<TurnoAgendaDTO> turnos = agendaVisible(
                turnoRepo.findAgendaSucursalPorDiaActuales(sucursalId, desde, hasta, estadoTurno),
                GRUPO_EMPLEADO);
        java.time.DayOfWeek dow = fecha.getDayOfWeek();
        List<Usuario> activos = usuarioRepository.findActivosBySucursalId(sucursalId);
        Set<Integer> idsActivos = activos.stream().map(u -> u.getId()).collect(Collectors.toSet());
        Set<Integer> trabajan = diasLaborablesService.empleadosQueTrabajanElDia(sucursalId, idsActivos, dow);
        List<EmpleadoAgendaDTO> empleados = new ArrayList<>();
        for (Usuario u : activos) {
            if (trabajan.contains(u.getId())) {
                empleados.add(new EmpleadoAgendaDTO(u.getId(), u.getNombre(), u.getApellido(),
                        FotoPerfilUsuario.resolver(u.getFotoPerfil())));
            }
        }
        return new AgendaSucursalDiaDTO(empleados, turnos);
    }

    /**
     * Turnos del cliente paginados: 10 por página, con el filtro de estado resuelto
     * en la consulta y el total calculado con ese mismo filtro.
     *
     * @param clienteEmail email del cliente autenticado
     * @param estadoTurno  estado a filtrar, o null para incluir todos
     * @param pagina       número de página en texto, validado por PaginacionUtil
     * @return página de resúmenes con su total
     */
    public PaginaDTO<TurnoMiniDTO> listarTurnosPorClientePaginado(
            String clienteEmail, EstadoTurno estadoTurno, String pagina) {

        return pagina(turnoRepo.findPageByClienteEmail(clienteEmail, estadoTurno,
                PageRequest.of(PaginacionUtil.pagina(pagina), PaginacionUtil.TAMANO_PAGINA)));
    }

    /**
     * @param resultado página devuelta por Spring Data
     * @return misma página y totales en el DTO de respuesta del API
     */
    private PaginaDTO<TurnoMiniDTO> pagina(Page<TurnoMiniDTO> resultado) {
        return new PaginaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                resultado.getNumber(),
                resultado.getSize());
    }


    /**
     * Detalle del turno para su cliente: incluye datos actuales del empleado y de la
     * sucursal, la reseña si existe y el plazo de pago que corresponde al turno.
     *
     * @param clienteEmail email del cliente propietario del turno
     * @param turnoId      turno consultado
     * @return detalle del turno con minutosVencimientoPago calculados por el backend
     * @throws ForbiddenException si el turno pertenece a otro cliente
     * @throws NotFoundException  si el turno no existe
     */
    public TurnoClienteResponseDTO verDetalleTurnoPropio(String clienteEmail,
                                                         Integer turnoId) {

        Turno t = listarTurnoPorId(turnoId);

        if (!t.getCliente().getEmail().equals(clienteEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        Usuario c = t.getCliente();
        Usuario e = t.getEmpleado();
        Servicio s = t.getServicio();

        UsuarioMiniDTO cl = new UsuarioMiniDTO(c.getNombre(), c.getApellido());

        UsuarioMiniDTO emp = new UsuarioMiniDTO(e.getNombre(), e.getApellido());

        ServicioTurnoResponseDTO serv = new ServicioTurnoResponseDTO(
                s.getId(), s.getNombre(), s.getPrecio(), s.getDuracion());

        ReseniaResponseDTO resenia = null;

        if (t.getResenia() != null) {
            Resenia r = t.getResenia();
            resenia = new ReseniaResponseDTO(
                    r.getPuntuacion(), r.getComentario(), r.getFechaResenia());
        }

        Sucursal sucursal = s.getSucursal();

        return new TurnoClienteResponseDTO(t.getFechaReserva(), t.getFechaHora(), t.getEstado(),
                emp, serv, cl, resenia,
                datosSucursal(sucursal), e.isActivo(),
                sucursalService.empleadoPertenece(sucursal.getId(), e.getId()),
                sucursal.isActivo(),
                PlazoPagoTurno.minutos(t.getFechaHora(), t.getFechaReserva()));
    }

    /**
     * Datos históricos de la sucursal del turno, sin depender de que siga activa.
     *
     * @param sucursal sucursal del servicio reservado
     * @return datos de la sucursal, o null si la relación no está disponible
     */
    private SucursalTurnoResponseDTO datosSucursal(Sucursal sucursal) {
        if (sucursal == null) return null;
        return new SucursalTurnoResponseDTO(
                sucursal.getId(), sucursal.getNombre(), sucursal.getDireccion(),
                sucursal.getTelefono(),
                sucursal.getCategoria() == null ? null
                        : sucursal.getCategoria().getCategoria().name(),
                FotoPerfilUsuario.resolver(sucursal.getFotoPerfil()),
                sucursal.isPermitePagoEnLocal());
    }


    /**
     * Carga el turno con todas las relaciones que necesitan los DTO de detalle.
     *
     * @param id identificador del turno
     * @return turno con cliente, empleado, servicio, sucursal y reseña
     * @throws NotFoundException si el turno no existe
     */
    public Turno listarTurnoPorId(Integer id) {
        return turnoRepo.findByIdConDetalles(id)
                .orElseThrow(() -> new NotFoundException("No se encontró el turno"));
    }


    /**
     * Guarda una reseña única del cliente en un turno ya realizado y avisa al
     * empleado asignado y al empleador de la sucursal.
     *
     * @param turnoId      turno realizado que se reseña
     * @param reseniaDto   puntuación y comentario
     * @param clienteEmail email del cliente propietario del turno
     * @throws ForbiddenException si el turno pertenece a otro cliente
     * @throws ConflictException  si el turno no está REALIZADO o ya fue reseñado
     * @throws NotFoundException  si el turno no existe
     */
    @Transactional
    public void reseniarTurno(Integer turnoId, ReseniaCrearDTO reseniaDto,
                              String clienteEmail) {

        Turno turno = listarTurnoPorId(turnoId);

        if (!turno.getCliente().getEmail().equals(clienteEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        if (turno.getEstado() != EstadoTurno.REALIZADO) {
            throw new ConflictException("Solo se pueden reseñar turnos realizados");
        }

        if (turno.getResenia() != null) {
            throw new ConflictException("El turno ya fue reseñado");
        }

        reseniaService.guardarResenia(reseniaDto, turno);

        notificacionEventosService.reseniaPublicada(turno);
    }


    /**
     * Confirma un turno cuando llega un pago acreditado. La actualización condicional
     * acepta tanto PENDIENTE como PAGO_RECHAZADO, de modo que un pago que se aprueba
     * después del vencimiento también habilita el turno. Solo notifica si la transición
     * llegó a aplicarse, para no duplicar avisos ante webhooks repetidos.
     *
     * @param turnoId turno del pago
     * @return estado final del turno leído de la base
     * @throws NotFoundException si el turno no existe
     */
    @Transactional
    public EstadoTurno setearPagoAprobado(Integer turnoId) {
        int actualizados = turnoRepo.actualizarEstadoSiEs(turnoId,
                List.of(EstadoTurno.PENDIENTE, EstadoTurno.PAGO_RECHAZADO),
                EstadoTurno.CONFIRMADO);
        EstadoTurno estado = estadoDeTurno(turnoId);

        if (actualizados > 0 && (estado == EstadoTurno.CONFIRMADO
                || estado == EstadoTurno.REALIZADO)) {
            Turno actualizado = listarTurnoPorId(turnoId);
            // El origen efectivo puede ser PENDIENTE o PAGO_RECHAZADO; notificamos el estado confirmado persistido.
            notificacionEventosService.turnoCambioEstado(actualizado, null, EstadoTurno.CONFIRMADO);
        }
        return estado;
    }

    /**
     * Marca como PAGO_RECHAZADO un turno PENDIENTE cuando el pago falla. Si el turno
     * ya estaba confirmado no lo revierte: la actualización condicional afecta 0
     * filas y no se emite notificación.
     *
     * @param turnoId turno del pago fallido
     * @return estado final del turno leído de la base
     * @throws NotFoundException si el turno no existe
     */
    @Transactional
    public EstadoTurno setearPagoRechazado(Integer turnoId) {
        int actualizados = turnoRepo.actualizarEstadoSiEs(turnoId,
                List.of(EstadoTurno.PENDIENTE), EstadoTurno.PAGO_RECHAZADO);
        EstadoTurno estado = estadoDeTurno(turnoId);

        // Solo se avisa cuando el estado cambió.
        if (actualizados > 0 && estado == EstadoTurno.PAGO_RECHAZADO) {
            Turno actualizado = listarTurnoPorId(turnoId);
            notificacionEventosService.turnoCambioEstado(
                    actualizado, EstadoTurno.PENDIENTE, EstadoTurno.PAGO_RECHAZADO);
        }
        return estado;
    }

    /**
     * Consulta el estado actual sin modificar el turno, para que el webhook pueda
     * decidir si corresponde aplicar una transición.
     *
     * @param turnoId turno consultado
     * @return estado actual del turno
     * @throws NotFoundException si el turno no existe
     */
    public EstadoTurno verificarTurnoParaWebhook(Integer turnoId) {
        return estadoDeTurno(turnoId);
    }

    /**
     * Confirma un turno pendiente con pago presencial en la sucursal. No inicia
     * Mercado Pago, no espera webhooks y no registra pagos: solo confirma el turno
     * si el cliente es el dueño, la sucursal lo permite, el turno sigue PENDIENTE
     * y su plazo de pago no venció. La actualización es condicional para evitar
     * carreras con el vencimiento automático.
     *
     * @param turnoId      turno a confirmar
     * @param clienteEmail email del cliente autenticado
     * @throws ForbiddenException  si el turno pertenece a otro cliente
     * @throws ConflictException   si la modalidad no está habilitada, el turno no está
     *                             pendiente o el plazo venció
     * @throws NotFoundException   si el turno no existe
     */
    @Transactional
    public void confirmarPagoEnLocal(Integer turnoId, String clienteEmail) {
        Turno turno = listarTurnoPorId(turnoId);

        if (!turno.getCliente().getEmail().equals(clienteEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        Sucursal sucursal = turno.getServicio().getSucursal();
        if (sucursal == null || !sucursal.isPermitePagoEnLocal()) {
            throw new ConflictException("Esta sucursal no permite confirmar turnos con pago en el local");
        }

        if (turno.getEstado() != EstadoTurno.PENDIENTE) {
            throw new ConflictException("Solo se pueden confirmar en el local turnos pendientes");
        }

        int minutos = PlazoPagoTurno.minutos(turno.getFechaHora(), turno.getFechaReserva());
        LocalDateTime limite = PlazoPagoTurno.ahora().minusMinutes(minutos);
        LocalDateTime inicio = turno.getFechaModificacionEstado() != null
                ? turno.getFechaModificacionEstado() : turno.getFechaReserva();
        if (inicio == null || !inicio.isAfter(limite)) {
            throw new ConflictException("El turno venció y ya no puede confirmarse con pago en el local");
        }

        int actualizados = turnoRepo.confirmarPendienteNoVencidoSiEs(
                turnoId, EstadoTurno.PENDIENTE, EstadoTurno.CONFIRMADO, limite);
        EstadoTurno estado = estadoDeTurno(turnoId);

        if (actualizados > 0 && (estado == EstadoTurno.CONFIRMADO || estado == EstadoTurno.REALIZADO)) {
            notificacionEventosService.turnoCambioEstado(
                    turno, EstadoTurno.PENDIENTE, EstadoTurno.CONFIRMADO);
            return;
        }

        // Si no actualizó, releer el estado para responder de forma segura.
        if (estado == EstadoTurno.CONFIRMADO || estado == EstadoTurno.REALIZADO) {
            return; // ya confirmado por otra operación concurrente
        }
        if (estado == EstadoTurno.PENDIENTE) {
            throw new ConflictException("El turno venció y ya no puede confirmarse con pago en el local");
        }
        throw new ConflictException("Solo se pueden confirmar en el local turnos pendientes");
    }

    /**
     * @param turnoId turno consultado
     * @return estado actual leído sin cargar la entidad completa
     * @throws NotFoundException si el turno no existe
     */
    private EstadoTurno estadoDeTurno(Integer turnoId) {
        return turnoRepo.findEstadoById(turnoId)
                .orElseThrow(() -> new NotFoundException("No se encontró el turno"));
    }


    /**
     * Comprueba que el intervalo nuevo deje 30 minutos libres a cada lado de cada
     * turno PENDIENTE o CONFIRMADO del cliente, sin importar la fecha de esos turnos.
     *
     * @param clienteId      cliente cuya agenda se valida
     * @param inicioNuevo    inicio del turno que se quiere reservar
     * @param duracionNuevo  duración en minutos del servicio solicitado
     * @param turnoIdExcluir parámetro heredado: no se usa porque la reserva siempre es nueva
     * @throws ConflictException si alguna reserva vigente del cliente queda a menos de 30 minutos
     */
    private void validarSeparacionMinimaCliente(Integer clienteId, LocalDateTime inicioNuevo,
                                                Integer duracionNuevo, Integer turnoIdExcluir) {
        if (clienteId == null) return;
        LocalDateTime finNuevo = inicioNuevo.plusMinutes(duracionNuevo);
        List<TurnoDisponibilidadDTO> bloqueantes = turnoRepo.findBloqueantesPorCliente(
                clienteId, ESTADOS_BLOQUEANTES_CLIENTE);
        boolean conflicto = bloqueantes.stream().anyMatch(t -> seSuperponeConSeparacion(inicioNuevo, finNuevo, t.getFechaHora(), t.getFechaHora().plusMinutes(t.getDuracionServicio())));
        if (conflicto) {
            throw new ConflictException(
                    "No podés reservar este turno porque debés tener al menos 30 minutos libres entre tus turnos");
        }
    }

    /**
     * Devuelve los turnos vigentes del cliente que deben respetarse al buscar
     * disponibilidad. Las identidades anónimas no bloquean ningún horario.
     *
     * @param clienteEmail email del cliente autenticado
     * @return intervalos bloqueantes, o lista vacía para consultas sin cliente
     */
    private List<TurnoDisponibilidadDTO> listarTurnosBloqueantesCliente(String clienteEmail) {
        if (clienteEmail == null || clienteEmail.isBlank() || "anonymousUser".equals(clienteEmail)) {
            return Collections.emptyList();
        }
        Usuario cliente = usuarioService.listarUsuarioPorEmail(clienteEmail);
        return turnoRepo.findBloqueantesPorCliente(cliente.getId(), ESTADOS_BLOQUEANTES_CLIENTE);
    }

    /**
     * @param turnosCliente intervalos vigentes ya obtenidos del cliente
     * @param inicioNuevo   inicio del slot evaluado
     * @param finNuevo      fin del slot evaluado
     * @return true si el slot mantiene 30 minutos de separación con todos los turnos
     */
    private boolean respetaSeparacionMinimaCliente(List<TurnoDisponibilidadDTO> turnosCliente,
                                                   LocalDateTime inicioNuevo, LocalDateTime finNuevo) {
        return turnosCliente.stream().noneMatch(t -> seSuperponeConSeparacion(inicioNuevo, finNuevo, t.getFechaHora(), t.getFechaHora().plusMinutes(t.getDuracionServicio())));
    }

    /**
     * Comprueba el solape ensanchando ambos intervalos 30 minutos: equivale a exigir
     * que quede media hora libre entre el fin de una reserva y el inicio de la otra.
     *
     * @param inicioNuevo     inicio del intervalo evaluado
     * @param finNuevo        fin del intervalo evaluado
     * @param inicioExistente inicio del turno del cliente
     * @param finExistente    fin del turno del cliente
     * @return true si no hay separación suficiente entre ambos intervalos
     */
    private boolean seSuperponeConSeparacion(LocalDateTime inicioNuevo, LocalDateTime finNuevo,
                                             LocalDateTime inicioExistente, LocalDateTime finExistente) {
        return inicioNuevo.isBefore(finExistente.plusMinutes(MINUTOS_SEPARACION_CLIENTE))
                && finNuevo.plusMinutes(MINUTOS_SEPARACION_CLIENTE).isAfter(inicioExistente);
    }
}
