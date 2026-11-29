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
import com.gg.turnlook.features.payment.PaymentState;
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





@Service
public class TurnoService {


    // Los clientes del listado simple reciben solo la primera pagina; la
    // navegacion completa usa los endpoints paginados.
    private static final int LIMITE_TURNOS_CLIENTE = PaginacionUtil.TAMANO_PAGINA;
    private static final int LIMITE_TURNOS_SUCURSAL = PaginacionUtil.TAMANO_PAGINA;

    // Ventana de reservas: dias hacia adelante y granularidad de los slots.
    private static final int DIAS_DISPONIBILIDAD = 70;
    private static final int INTERVALO_MINUTOS = 30;
    private static final int MINUTOS_SEPARACION_CLIENTE = 30;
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


    /// METODOS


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

        // US-NOT-04: la reserva ya quedó persistida; avisar es secundario.
        notificacionEventosService.turnoReservado(turnoFinal);
    }


    private void validarHorarioReserva(LocalDateTime fechaHora, Servicio servicio) {

        if (fechaHora.toLocalDate().isAfter(LocalDate.now().plusDays(DIAS_DISPONIBILIDAD - 1))) {
            throw new BadRequestException("Solo se pueden reservar turnos dentro de los próximos "
                    + DIAS_DISPONIBILIDAD + " días");
        }

        Sucursal sucursal = servicio.getSucursal();
        LocalTime inicio = fechaHora.toLocalTime();
        LocalTime fin = inicio.plusMinutes(servicio.getDuracion());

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


    public List<DisponibilidadDTO> verDisponibilidad(Integer empleadoId, Integer servicioId) {
        return verDisponibilidad(empleadoId, servicioId, null);
    }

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


    // ver si faltan mas validaciones
    public void cancelarTurno(Integer turnoId, String empleadorEmail) {

        Turno turno = listarTurnoPorId(turnoId);

        if (!turno.getServicio().getSucursal().getEmpleador().getEmail()
                .equals(empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        // Se conserva la regla actual: solo se cancelan turnos confirmados.
        if (turno.getEstado() != EstadoTurno.CONFIRMADO) {
            throw new ConflictException("El turno no está confirmado");
        }

        turno.setEstado(EstadoTurno.CANCELADO);
        turno.setFechaModificacionEstado(LocalDateTime.now());
        turnoRepo.save(turno);

        notificacionEventosService.turnoCancelado(turno);
    }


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

        turno.setEstado(EstadoTurno.REALIZADO);
        turno.setFechaModificacionEstado(LocalDateTime.now());
        turnoRepo.save(turno);

        notificacionEventosService.turnoFinalizado(turno);
    }


    /**
     * Rechaza por vencimiento del pago los turnos que siguen pendientes. Reutiliza la
     * evaluación periódica existente y la fecha en que el turno pasó a PENDIENTE
     * (o la de creación, si no la tiene). El plazo depende de si el turno es del mismo
     * día local de la reserva: 10 minutos en ese caso, 20 en los demás.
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
                    limite, PaymentState.CAPTURED);
            rechazados += actualizados;
            if (actualizados > 0) {
                notificacionEventosService.pagoRechazado(
                        () -> listarTurnoPorId(turno.getId()));
            }
        }
        return rechazados;
    }

    @Transactional
    public int cancelarTurnosPendientesExpirados() {
        return cancelarTurnosPendientesVencidos();
    }

    @Transactional
    public int cancelarTurnosVencidos() {
        return cancelarTurnosPendientesVencidos();
    }

    @Transactional
    public int procesarTurnosPendientesVencidos() {
        return cancelarTurnosPendientesVencidos();
    }

    public List<TurnoMiniDTO> listarTurnosPorSucursal(
            Integer sucursalId, String empleadorEmail, EstadoTurno estadoTurno) {

        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);

        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        return turnoRepo.findMiniByServicioSucursalIdAndEstado(sucursal.getId(),
                estadoTurno, PageRequest.of(0, LIMITE_TURNOS_SUCURSAL));
    }

    /** Historial de la sucursal: 10 turnos por pagina, filtro y total en SQL. */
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

    /** Turnos asignados al empleado: 10 por pagina con el mismo filtro. */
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
                sucursal.isActivo());
    }


    public List<TurnoMiniDTO> listarTurnosPorCliente(String clienteEmail) {

        return turnoRepo.findMiniByClienteEmail(clienteEmail,
                PageRequest.of(0, LIMITE_TURNOS_CLIENTE));
    }

    private static final Function<Turno, Integer> GRUPO_CLIENTE =
            t -> t.getCliente() == null ? null : t.getCliente().getId();
    private static final Function<Turno, Integer> GRUPO_EMPLEADO =
            t -> t.getEmpleado() == null ? null : t.getEmpleado().getId();

    /**
     * Aplica la regla de superposición antes de construir la respuesta: se filtra por
     * cliente o empleado según el contexto y solo después se mapea al DTO de agenda.
     * El contrato JSON no cambia: fechaReserva no se expone.
     */
    private List<TurnoAgendaDTO> agendaVisible(
            List<Turno> turnos, Function<Turno, Integer> grupo) {
        return FiltroTurnosSuperpuestos.conservarVisibles(turnos, grupo).stream()
                .map(this::aTurnoAgendaDTO)
                .toList();
    }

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

    /** Agenda diaria para cliente (solo turnos del cliente en el dia, filtro por estado). */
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

    public List<java.time.LocalDate> listarDiasConTurnoCliente(
            String clienteEmail, java.time.LocalDate desde, java.time.LocalDate hasta, EstadoTurno estadoTurno) {
        if (desde == null || hasta == null) throw new BadRequestException("El rango de fechas es obligatorio");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        if (hasta.isBefore(desde)) throw new BadRequestException("Rango de fechas inválido");
        return turnoRepo.findDiasConTurnoCliente(clienteEmail, desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(), estadoTurno);
    }

    /** Agenda diaria de turnos asignados al empleado en la sucursal (por dia). */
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

    /** Agenda diaria del historial de sucursal (por dia). */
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

    public List<java.time.LocalDate> listarDiasConTurnoSucursal(
            Integer sucursalId, String empleadorEmail, java.time.LocalDate desde, java.time.LocalDate hasta, EstadoTurno estadoTurno) {
        if (desde == null || hasta == null) throw new BadRequestException("El rango de fechas es obligatorio");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        if (hasta.isBefore(desde)) throw new BadRequestException("Rango de fechas inválido");
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        // Debe coincidir con lo que la agenda diaria puede mostrar: solo turnos
        // de empleados activos que trabajan ese día. Si no, el calendario
        // habilita fechas cuya agenda sale vacía.
        Set<Integer> idsActivos = usuarioRepository.findActivosBySucursalId(sucursalId).stream()
                .map(Usuario::getId)
                .collect(Collectors.toSet());
        Map<DayOfWeek, Set<Integer>> trabajanPorDia = new EnumMap<>(DayOfWeek.class);
        Set<java.time.LocalDate> fechasConTurno = new TreeSet<>();
        List<Turno> turnos = FiltroTurnosSuperpuestos.conservarVisibles(
                turnoRepo.findAgendaSucursalPorDia(
                        sucursalId, desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(), estadoTurno),
                GRUPO_EMPLEADO);
        for (Turno turno : turnos) {
            Integer empleadoId = turno.getEmpleado() == null ? null : turno.getEmpleado().getId();
            if (empleadoId == null || !idsActivos.contains(empleadoId)) continue;
            java.time.LocalDate fecha = turno.getFechaHora().toLocalDate();
            DayOfWeek dia = fecha.getDayOfWeek();
            Set<Integer> trabajan = trabajanPorDia.computeIfAbsent(dia,
                    d -> diasLaborablesService.empleadosQueTrabajanElDia(sucursalId, idsActivos, d));
            if (trabajan.contains(empleadoId)) fechasConTurno.add(fecha);
        }
        return new ArrayList<>(fechasConTurno);
    }

    /** Agenda diaria de sucursal + empleados que trabajan ese dia (para columnas). */
    public AgendaSucursalDiaDTO listarAgendaSucursalDiaEmpleados(
            Integer sucursalId, String empleadorEmail, java.time.LocalDate fecha, EstadoTurno estadoTurno) {
        if (fecha == null) throw new BadRequestException("La fecha es obligatoria");
        if (estadoTurno == null) throw new BadRequestException("El estado es obligatorio");
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
        java.time.LocalDateTime desde = fecha.atStartOfDay();
        java.time.LocalDateTime hasta = fecha.plusDays(1).atStartOfDay();
        List<TurnoAgendaDTO> turnos = agendaVisible(
                turnoRepo.findAgendaSucursalPorDia(sucursalId, desde, hasta, estadoTurno),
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

    /** Mis turnos: 10 por pagina, filtro opcional en base y total coherente con el filtro. */
    public PaginaDTO<TurnoMiniDTO> listarTurnosPorClientePaginado(
            String clienteEmail, EstadoTurno estadoTurno, String pagina) {

        return pagina(turnoRepo.findPageByClienteEmail(clienteEmail, estadoTurno,
                PageRequest.of(PaginacionUtil.pagina(pagina), PaginacionUtil.TAMANO_PAGINA)));
    }

    private PaginaDTO<TurnoMiniDTO> pagina(Page<TurnoMiniDTO> resultado) {
        return new PaginaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                resultado.getNumber(),
                resultado.getSize());
    }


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

    /** Datos históricos de la sucursal del turno, sin depender de que siga activa. */
    private SucursalTurnoResponseDTO datosSucursal(Sucursal sucursal) {
        if (sucursal == null) return null;
        return new SucursalTurnoResponseDTO(
                sucursal.getId(), sucursal.getNombre(), sucursal.getDireccion(),
                sucursal.getTelefono(),
                sucursal.getCategoria() == null ? null
                        : sucursal.getCategoria().getCategoria().name(),
                FotoPerfilUsuario.resolver(sucursal.getFotoPerfil()));
    }


    public Turno listarTurnoPorId(Integer id) {
        return turnoRepo.findByIdConDetalles(id)
                .orElseThrow(() -> new NotFoundException("No se encontró el turno"));
    }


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


    @Transactional
    public EstadoTurno setearPagoAprobado(Integer turnoId) {
        int actualizados = turnoRepo.actualizarEstadoSiEs(turnoId,
                List.of(EstadoTurno.PENDIENTE, EstadoTurno.PAGO_RECHAZADO),
                EstadoTurno.CONFIRMADO);
        EstadoTurno estado = estadoDeTurno(turnoId);

        if (actualizados > 0 && (estado == EstadoTurno.CONFIRMADO
                || estado == EstadoTurno.REALIZADO)) {
            notificacionEventosService.pagoAprobado(() -> listarTurnoPorId(turnoId));
        }
        return estado;
    }

    @Transactional
    public EstadoTurno setearPagoRechazado(Integer turnoId) {
        int actualizados = turnoRepo.actualizarEstadoSiEs(turnoId,
                List.of(EstadoTurno.PENDIENTE), EstadoTurno.PAGO_RECHAZADO);
        EstadoTurno estado = estadoDeTurno(turnoId);

        // Sólo se avisa cuando el estado cambió: evita duplicados por webhooks repetidos.
        if (actualizados > 0 && estado == EstadoTurno.PAGO_RECHAZADO) {
            notificacionEventosService.pagoRechazado(() -> listarTurnoPorId(turnoId));
        }
        return estado;
    }

    public EstadoTurno verificarTurnoParaWebhook(Integer turnoId) {
        return estadoDeTurno(turnoId);
    }

    private EstadoTurno estadoDeTurno(Integer turnoId) {
        return turnoRepo.findEstadoById(turnoId)
                .orElseThrow(() -> new NotFoundException("No se encontró el turno"));
    }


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

    private List<TurnoDisponibilidadDTO> listarTurnosBloqueantesCliente(String clienteEmail) {
        if (clienteEmail == null || clienteEmail.isBlank() || "anonymousUser".equals(clienteEmail)) {
            return Collections.emptyList();
        }
        Usuario cliente = usuarioService.listarUsuarioPorEmail(clienteEmail);
        return turnoRepo.findBloqueantesPorCliente(cliente.getId(), ESTADOS_BLOQUEANTES_CLIENTE);
    }

    private boolean respetaSeparacionMinimaCliente(List<TurnoDisponibilidadDTO> turnosCliente,
                                                   LocalDateTime inicioNuevo, LocalDateTime finNuevo) {
        return turnosCliente.stream().noneMatch(t -> seSuperponeConSeparacion(inicioNuevo, finNuevo, t.getFechaHora(), t.getFechaHora().plusMinutes(t.getDuracionServicio())));
    }

    private boolean seSuperponeConSeparacion(LocalDateTime inicioNuevo, LocalDateTime finNuevo,
                                             LocalDateTime inicioExistente, LocalDateTime finExistente) {
        return inicioNuevo.isBefore(finExistente.plusMinutes(MINUTOS_SEPARACION_CLIENTE))
                && finNuevo.plusMinutes(MINUTOS_SEPARACION_CLIENTE).isAfter(inicioExistente);
    }
}
