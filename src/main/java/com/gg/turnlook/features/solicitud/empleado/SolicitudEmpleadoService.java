package com.gg.turnlook.features.solicitud.empleado;

import com.gg.turnlook.common.dto.PaginaDTO;
import com.gg.turnlook.common.dto.VistaPreviaDTO;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.util.PaginacionUtil;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.common.util.DiasSemanaUtil;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.resenia.ReseniaService.ResumenPuntuacion;
import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.solicitud.empleado.dto.SolicitudEmpleadoMiniPropiaDTO;
import com.gg.turnlook.features.solicitud.empleado.dto.SolicitudEmpleadoMiniSucursalDTO;
import com.gg.turnlook.features.solicitud.empleado.dto.SolicitudEmpleadoResponseDTO;
import com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorMiniDTO;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.dto.SucursalMiniDTO;
import com.gg.turnlook.features.usuario.FotoPerfilUsuario;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.dto.UsuarioResponseDTO;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import com.gg.turnlook.features.usuario.rol.RolService;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;





/**
 * Gestiona las invitaciones que una sucursal envía a un usuario para trabajar
 * en ella. Solo el invitado puede aceptar o rechazar; la aceptación otorga el
 * rol EMPLEADO y agrega al usuario a la sucursal. Los listados excluyen las
 * solicitudes de sucursales dadas de baja.
 */
@Service
public class SolicitudEmpleadoService {


    // El contenedor inicial trae 3 o 5 según el flujo; el historial completo
    // se navega en páginas de 10.
    private static final int LIMITE_VISTA_PREVIA = 5;
    private static final int LIMITE_VISTA_PREVIA_SUCURSAL = 3;


    /** Repositorio de invitaciones, con proyecciones y carga del detalle. */
    private final SolicitudEmpleadoRepository solicitudEmpleadoRepo;
    /** Servicio de sucursales, usado para autorizar y vincular al empleado. */
    private final SucursalService sucursalService;
    /** Servicio de reseñas, usado para las puntuaciones del detalle. */
    private final ReseniaService reseniaService;
    /** Servicio de roles, usado para otorgar el rol EMPLEADO. */
    private final RolService rolService;
    /** Servicio de usuarios, usado para asignar el rol al invitado. */
    private final UsuarioService usuarioService;
    private final NotificacionEventosService notificaciones;


    /**
     * Inicializa el servicio con sus colaboradores.
     *
     * @param solicitudEmpleadoRepo repositorio de invitaciones
     * @param sucursalService servicio de sucursales
     * @param reseniaService servicio de reseñas
     * @param rolService servicio de roles
     * @param usuarioService servicio de usuarios
     */
    public SolicitudEmpleadoService(SolicitudEmpleadoRepository solicitudEmpleadoRepo, SucursalService sucursalService,
                                    ReseniaService reseniaService, RolService rolService, UsuarioService usuarioService,
                                    NotificacionEventosService notificaciones) {
        this.solicitudEmpleadoRepo = solicitudEmpleadoRepo;
        this.sucursalService = sucursalService;
        this.reseniaService = reseniaService;
        this.rolService = rolService;
        this.usuarioService = usuarioService;
        this.notificaciones = notificaciones;
    }



    /**
     * Vista previa de las 3 invitaciones más recientes enviadas por una
     * sucursal. Requiere que el empleador autenticado sea el de la sucursal.
     *
     * @param sucursalId identificador de la sucursal
     * @param empleadorEmail email del empleador autenticado
     * @return resúmenes recientes, total e indicador de más historial
     * @throws ForbiddenException si el empleador no pertenece a la sucursal
     */
    public VistaPreviaDTO<SolicitudEmpleadoMiniSucursalDTO> listarSolicitudesEnviadas(
            Integer sucursalId, String empleadorEmail) {

        Sucursal sucursal = sucursalAutorizada(sucursalId, empleadorEmail);
        Page<SolicitudEmpleadoMiniSucursalDTO> resultado = solicitudEmpleadoRepo
                .findPageMiniBySucursalId(sucursal.getId(),
                        PageRequest.of(0, LIMITE_VISTA_PREVIA_SUCURSAL));

        return new VistaPreviaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalElements() > LIMITE_VISTA_PREVIA_SUCURSAL);
    }

    /**
     * Historial completo de invitaciones enviadas por la sucursal, de 10 en 10.
     *
     * @param sucursalId identificador de la sucursal
     * @param empleadorEmail email del empleador autenticado
     * @param pagina índice de página recibido como texto
     * @return página de resúmenes con metadatos para navegar el historial
     * @throws ForbiddenException si el empleador no pertenece a la sucursal
     */
    public PaginaDTO<SolicitudEmpleadoMiniSucursalDTO> listarSolicitudesEnviadasPaginadas(
            Integer sucursalId, String empleadorEmail, String pagina) {

        Sucursal sucursal = sucursalAutorizada(sucursalId, empleadorEmail);
        Page<SolicitudEmpleadoMiniSucursalDTO> resultado = solicitudEmpleadoRepo
                .findPageMiniBySucursalId(sucursal.getId(),
                        PageRequest.of(PaginacionUtil.pagina(pagina),
                                PaginacionUtil.TAMANO_PAGINA));

        return new PaginaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                resultado.getNumber(),
                resultado.getSize());
    }


    /**
     * Vista previa de las 5 invitaciones más recientes recibidas por el usuario.
     *
     * @param userEmail email del invitado autenticado
     * @return resúmenes recientes, total e indicador de más historial
     */
    public VistaPreviaDTO<SolicitudEmpleadoMiniPropiaDTO> listarSolicitudesRecibidas(
            String userEmail) {

        // Consulta anterior a la optimización. Reemplazada por findMiniByEmpleadoEmail.
        // return solicitudEmpleadoRepo.findByEmpleadoEmail(userEmail)
        //         .stream()
        //         .map(sol -> new SolicitudEmpleadoMiniPropiaDTO(
        //                 sol.getId(), sol.getSucursal().getNombre(), sol.getFechaSolicitud())
        //         ).toList();
        Page<SolicitudEmpleadoMiniPropiaDTO> resultado = solicitudEmpleadoRepo
                .findPageByEmpleadoEmail(userEmail, PageRequest.of(0, LIMITE_VISTA_PREVIA));

        return new VistaPreviaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalElements() > LIMITE_VISTA_PREVIA);
    }

    /**
     * Historial completo de invitaciones recibidas, de 10 en 10.
     *
     * @param userEmail email del invitado autenticado
     * @param pagina índice de página recibido como texto
     * @return página de resúmenes con metadatos para navegar el historial
     */
    public PaginaDTO<SolicitudEmpleadoMiniPropiaDTO> listarSolicitudesRecibidasPaginadas(
            String userEmail, String pagina) {

        Page<SolicitudEmpleadoMiniPropiaDTO> resultado = solicitudEmpleadoRepo
                .findPageByEmpleadoEmail(userEmail,
                        PageRequest.of(PaginacionUtil.pagina(pagina),
                                PaginacionUtil.TAMANO_PAGINA));

        return new PaginaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                resultado.getNumber(),
                resultado.getSize());
    }


    /**
     * Devuelve el detalle de la invitación. Solo puede verla el usuario invitado
     * o el empleador de la sucursal; además, la consulta excluye sucursales dadas
     * de baja.
     *
     * @param solicitudId identificador de la invitación
     * @param userEmail email del usuario autenticado
     * @return detalle con empleado y sucursal (categoría, fotos y puntuaciones)
     * @throws NotFoundException si la invitación no existe o su sucursal está inactiva
     * @throws ForbiddenException si el usuario no es el invitado ni el empleador
     */
    public SolicitudEmpleadoResponseDTO verDetallesSolicitud(
            Integer solicitudId, String userEmail) {

        SolicitudEmpleado solicitud = listarSolicitudPorId(solicitudId);

        // El invitado y el empleador de la sucursal son los únicos que pueden
        // consultar este detalle, aunque la sucursal sea pública en otros flujos.
        if (!solicitud.getEmpleado().getEmail().equals(userEmail) &&
                !solicitud.getSucursal().getEmpleador().getEmail().equals(userEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        SolicitudEmpleadoResponseDTO detalle = mapearSolicitud(solicitud);
        detalle.setEsInvitado(solicitud.getEmpleado().getEmail().equals(userEmail));
        return detalle;
    }


    /**
     * Convierte la invitación en el DTO de detalle. Las puntuaciones de la
     * sucursal se obtienen en una sola consulta y los días de apertura se
     * traducen a nombres para la respuesta.
     *
     * @param solicitud invitación con empleado y sucursal precargados
     * @return detalle listo para la respuesta
     */
    private SolicitudEmpleadoResponseDTO mapearSolicitud(SolicitudEmpleado solicitud) {

        SolicitudEmpleadoResponseDTO solicitudDTO = new SolicitudEmpleadoResponseDTO();

        solicitudDTO.setId(solicitud.getId());

        solicitudDTO.setEstadoSolicitud(solicitud.getEstado());

        solicitudDTO.setFechaSolicitud(solicitud.getFechaSolicitud());

        Usuario e = solicitud.getEmpleado();
        UsuarioResponseDTO empleado = new UsuarioResponseDTO(
                e.getId(), e.getNombre(), e.getApellido(),
                e.getEmail(), FotoPerfilUsuario.resolver(e.getFotoPerfil()));

        solicitudDTO.setEmpleado(empleado);

        Sucursal s = solicitud.getSucursal();

        // Consulta anterior a la optimización. Reemplazada por getPuntuacionesSucursales.
        // reseniaService.getPuntuacionPromedioSucursal(s.getId()),
        // reseniaService.getPuntuacionesTotalesSucursal(s.getId()),
        Map<Integer, ResumenPuntuacion> puntuaciones =
                reseniaService.getPuntuacionesSucursales(List.of(s.getId()));

        SucursalMiniDTO sucursal = new SucursalMiniDTO(
                s.getId(), s.getNombre(),
                s.getCategoria() == null ? null : s.getCategoria().getCategoria().name(),
                s.getFotoPerfil() == null ? null : s.getFotoPerfil().getFotoValida(),
                puntuacionDe(puntuaciones.get(s.getId())),
                cantidadDe(puntuaciones.get(s.getId())),
                DiasSemanaUtil.aNombres(s.getDiasApertura()),
                s.getLatitud(), s.getLongitud(),
                s.isPermitePagoEnLocal());

        solicitudDTO.setSucursal(sucursal);

        return solicitudDTO;
    }


    /**
     * Promedio con un decimal, o {@code null} cuando la sucursal no tiene reseñas.
     *
     * @param resumen resumen de puntuaciones, puede ser {@code null}
     * @return promedio redondeado o {@code null}
     */
    private static Double puntuacionDe(ResumenPuntuacion resumen) {

        return resumen == null ? null : resumen.promedioConUnDecimal();
    }


    /**
     * Cantidad de reseñas; cero cuando no hay resumen para la sucursal.
     *
     * @param resumen resumen de puntuaciones, puede ser {@code null}
     * @return cantidad de reseñas
     */
    private static Long cantidadDe(ResumenPuntuacion resumen) {

        return resumen == null ? 0L : resumen.cantidad();
    }


    /**
     * Acepta una invitación pendiente. En una sola transacción otorga el rol
     * EMPLEADO al invitado, lo agrega a la sucursal y marca la solicitud como
     * APROBADA. Solo el invitado puede aceptarla.
     *
     * @param solicitudId identificador de la invitación
     * @param userEmail email del invitado autenticado
     * @throws NotFoundException si la invitación no existe o su sucursal está inactiva
     * @throws ForbiddenException si el usuario no es el invitado
     * @throws ConflictException si la invitación ya estaba resuelta
     */
    @Transactional
    public void aceptarSolicitud(Integer solicitudId, String userEmail) {

        SolicitudEmpleado solicitud = buscarParaResolver(solicitudId);

        if (!solicitud.getEmpleado().getEmail().equals(userEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        if (solicitud.getEstado() != EstadoSolicitud.PENDIENTE) {
            throw new ConflictException("Solo se pueden aceptar solicitudes pendientes");
        }

        // El rol es global; la pertenencia a la sucursal se registra aparte.
        Rol empleado = rolService.listarPorRol(ERol.EMPLEADO);

        usuarioService.agregarRol(solicitud.getEmpleado(), empleado);

        sucursalService.guardarEmpleado(solicitud.getEmpleado(), solicitud.getSucursal());

        solicitud.setEstado(EstadoSolicitud.APROBADA);
        solicitudEmpleadoRepo.save(solicitud);
        notificaciones.invitacionResuelta(solicitud, true);
    }


    /**
     * Rechaza una invitación pendiente sin cambiar roles ni vincular al usuario
     * a la sucursal. Solo el invitado puede rechazarla.
     *
     * @param solicitudId identificador de la invitación
     * @param userEmail email del invitado autenticado
     * @throws NotFoundException si la invitación no existe o su sucursal está inactiva
     * @throws ForbiddenException si el usuario no es el invitado
     * @throws ConflictException si la invitación ya estaba resuelta
     */
    @Transactional
    public void rechazarSolicitud(Integer solicitudId, String userEmail) {

        SolicitudEmpleado solicitud = buscarParaResolver(solicitudId);

        if (!solicitud.getEmpleado().getEmail().equals(userEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        if (solicitud.getEstado() != EstadoSolicitud.PENDIENTE) {
            throw new ConflictException("Solo se pueden rechazar solicitudes pendientes");
        }

        solicitud.setEstado(EstadoSolicitud.RECHAZADA);
        solicitudEmpleadoRepo.save(solicitud);
        notificaciones.invitacionResuelta(solicitud, false);
    }

    private SolicitudEmpleado buscarParaResolver(Integer solicitudId) {
        return solicitudEmpleadoRepo.findActivaParaResolver(solicitudId)
                .orElseThrow(() -> new NotFoundException("No se encontró la solicitud"));
    }

    /**
     * Resuelve la sucursal y comprueba que el email pertenezca a su empleador.
     *
     * @param sucursalId identificador de la sucursal
     * @param empleadorEmail email del usuario autenticado
     * @return la sucursal autorizada
     * @throws ForbiddenException si el usuario no es el empleador de la sucursal
     */
    private Sucursal sucursalAutorizada(Integer sucursalId, String empleadorEmail) {
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
        return sucursal;
    }


    /**
     * Busca la invitación por id precargando las relaciones que usan el detalle
     * y la decisión. La consulta excluye sucursales inactivas.
     *
     * @param solicitudId identificador de la invitación
     * @return la invitación encontrada
     * @throws NotFoundException si no existe o su sucursal está dada de baja
     */
    private SolicitudEmpleado listarSolicitudPorId(Integer solicitudId) {

        // Consulta anterior a la optimización. Reemplazada por findByIdConDetalle.
        // return solicitudEmpleadoRepo.findById(solicitudId)
        //         .orElseThrow(() -> new NotFoundException("No se encontró la solicitud"));
        return solicitudEmpleadoRepo.findByIdConDetalle(solicitudId)
                .orElseThrow(() -> new NotFoundException("No se encontró la solicitud"));
    }


}





