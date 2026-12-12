package com.gg.turnlook.features.solicitud.empleador;

import com.gg.turnlook.common.dto.PaginaDTO;
import com.gg.turnlook.common.dto.VistaPreviaDTO;
import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.util.PaginacionUtil;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.solicitud.empleador.dto.PaginaSolicitudesEmpleadorDTO;
import com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorCrearDTO;
import com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorMiniDTO;
import com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorResponseDTO;
import com.gg.turnlook.features.solicitud.empleador.dto.UbicacionSolicitudDTO;
import com.gg.turnlook.features.solicitud.empleador.dto.UbicacionSolicitudResponseDTO;
import com.gg.turnlook.features.usuario.FotoPerfilUsuario;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.dto.UsuarioResponseDTO;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import com.gg.turnlook.features.usuario.rol.RolService;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;




/**
 * Gestiona el ciclo de vida de las solicitudes para ser empleador.
 * Un usuario solo puede tener una solicitud PENDIENTE a la vez; al aprobarla se
 * le otorga el rol EMPLEADOR y se notifica la resolución. El rechazo permite
 * enviar una nueva solicitud.
 */
@Service
public class SolicitudEmpleadorService {


    // El contenedor inicial trae solo las últimas 3; el historial completo se
    // navega en páginas de 10.
    private static final int LIMITE_VISTA_PREVIA = 3;
    private static final int TAMANO_DEFECTO = PaginacionUtil.TAMANO_PAGINA;
    private static final int MOTIVO_MINIMO = 20;
    private static final int MOTIVO_MAXIMO = 3000;
    private static final int DIRECCION_MAXIMA = 500;
    private static final int PLACE_ID_MAXIMO = 255;
    private static final int UBICACIONES_MAXIMAS = 10;


    /** Repositorio de solicitudes y consultas de listado. */
    private final SolicitudEmpleadorRepository solicitudEmpleadorRepo;
    /** Servicio de usuarios, usado para resolver al solicitante y asignar roles. */
    private final UsuarioService usuarioService;
    /** Servicio de roles, usado para obtener el rol EMPLEADOR. */
    private final RolService rolService;
    /** Publicador de la notificación de solicitud resuelta. */
    private final NotificacionEventosService notificacionEventosService;


    /**
     * Inicializa el servicio con sus colaboradores.
     *
     * @param solicitudEmpleadorRepo repositorio de solicitudes
     * @param usuarioService servicio de usuarios
     * @param rolService servicio de roles
     * @param notificacionEventosService publicador de notificaciones
     */
    public SolicitudEmpleadorService(SolicitudEmpleadorRepository solicitudEmpleadorRepo, UsuarioService usuarioService, RolService rolService, NotificacionEventosService notificacionEventosService) {
        this.solicitudEmpleadorRepo = solicitudEmpleadorRepo;
        this.usuarioService = usuarioService;
        this.rolService = rolService;
        this.notificacionEventosService = notificacionEventosService;
    }


    /**
     * Registra una solicitud para el usuario autenticado con sus ubicaciones.
     * Valida motivo y ubicaciones, impide una segunda solicitud pendiente y
     * recorta los textos antes de persistir. El estado y la fecha los asigna
     * la entidad al persistir.
     *
     * @param solicitudEmpleador motivo y ubicaciones propuestas
     * @param userEmail email del usuario autenticado
     * @throws BadRequestException si el motivo o las ubicaciones no son válidos
     * @throws ConflictException si el usuario ya tiene una solicitud pendiente
     */
    @Transactional
    public void registrarSolicitud(SolicitudEmpleadorCrearDTO solicitudEmpleador,
                                   String userEmail) {

        validarMotivo(solicitudEmpleador.getMotivo());
        validarUbicaciones(solicitudEmpleador.getUbicaciones());

        Usuario usuario = usuarioService.listarUsuarioPorEmail(userEmail);

        // Solo se bloquea lo pendiente: una solicitud resuelta es histórico y
        // no impide volver a pedir el rol.
        if (solicitudEmpleadorRepo.existsByUsuarioIdAndEstado(
                usuario.getId(), EstadoSolicitud.PENDIENTE)) {

            throw new ConflictException("Ya tenes una solicitud pendiente");
        }

        SolicitudEmpleador solicitudFinal = new SolicitudEmpleador(
                solicitudEmpleador.getMotivo().trim(), usuario);

        // Cada ubicación se vincula en ambos sentidos y se persiste en cascada.
        for (UbicacionSolicitudDTO ubicacion : solicitudEmpleador.getUbicaciones()) {
            solicitudFinal.agregarUbicacion(new UbicacionSolicitud(
                    ubicacion.getDireccion().trim(),
                    ubicacion.getLatitud(),
                    ubicacion.getLongitud(),
                    ubicacion.getGooglePlaceId().trim()));
        }

        solicitudEmpleadorRepo.save(solicitudFinal);
        notificacionEventosService.solicitudEnviada(solicitudFinal);
        for (Usuario administrador : usuarioService.listarAdministradoresActivos()) {
            notificacionEventosService.solicitudRecibida(solicitudFinal, administrador);
        }
    }


    /**
     * Listado paginado para administración. Sin filtro incluye todos los estados,
     * incluso los históricos; el filtro y el OFFSET/LIMIT se resuelven en la
     * consulta, de modo que solo se traen los registros de la página pedida.
     * Los parámetros llegan como texto para responder 400 y no 500 cuando no
     * son enteros.
     *
     * @param estado filtro opcional por estado, sin distinción de mayúsculas
     * @param pagina índice de página, 0 por defecto
     * @param size tamaño solicitado, validado pero no usado: esta vista fija 10
     * @return página de resúmenes con los metadatos del total filtrado
     * @throws BadRequestException si el estado, la página o el tamaño son inválidos
     */
    @Transactional(readOnly = true)
    public PaginaSolicitudesEmpleadorDTO listarSolicitudesAdministrativas(
            String estado, String pagina, String size) {

        EstadoSolicitud filtro = parsearEstado(estado);
        int numeroPagina = parsearNumero(pagina, "page", 0);
        int tamanoSolicitado = parsearNumero(size, "size", TAMANO_DEFECTO);
        validarPaginacion(numeroPagina, tamanoSolicitado);

        // Tamaño fijo de esta historia: el cliente solo navega la página.
        Page<SolicitudEmpleadorMiniDTO> resultado = solicitudEmpleadorRepo.findMiniAdmin(
                filtro, PageRequest.of(numeroPagina, PaginacionUtil.TAMANO_PAGINA));

        return new PaginaSolicitudesEmpleadorDTO(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                resultado.getNumber(),
                resultado.getSize());
    }


    /**
     * Vista previa de las solicitudes enviadas por el usuario: las 3 más
     * recientes y un indicador de que existe más historial.
     *
     * @param userEmail email del solicitante autenticado
     * @return resúmenes recientes, total y bandera de paginación
     */
    @Transactional(readOnly = true)
    public VistaPreviaDTO<SolicitudEmpleadorMiniDTO> listarSolicitudesPropias(
            String userEmail) {

        Page<SolicitudEmpleadorMiniDTO> resultado = solicitudEmpleadorRepo
                .findPageByUsuarioEmail(userEmail, PageRequest.of(0, LIMITE_VISTA_PREVIA));

        return new VistaPreviaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalElements() > LIMITE_VISTA_PREVIA);
    }

    /**
     * Historial completo de solicitudes enviadas por el usuario, de 10 en 10.
     *
     * @param userEmail email del solicitante autenticado
     * @param pagina índice de página recibido como texto
     * @return página de resúmenes con metadatos para navegar el historial
     * @throws BadRequestException si la página no es un entero no negativo
     */
    @Transactional(readOnly = true)
    public PaginaDTO<SolicitudEmpleadorMiniDTO> listarSolicitudesPropiasPaginadas(
            String userEmail, String pagina) {

        Page<SolicitudEmpleadorMiniDTO> resultado = solicitudEmpleadorRepo
                .findPageByUsuarioEmail(userEmail,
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
     * Devuelve el detalle de una solicitud. Puede verla un administrador o el
     * usuario que la envió; en caso contrario se deniega el acceso.
     *
     * @param solicitudId identificador de la solicitud
     * @param userEmail email del usuario autenticado
     * @return detalle con solicitante y ubicaciones propuestas
     * @throws NotFoundException si la solicitud no existe
     * @throws ForbiddenException si el usuario no es administrador ni solicitante
     */
    @Transactional(readOnly = true)
    public SolicitudEmpleadorResponseDTO verDetallesSolicitud(Integer solicitudId,
                                                              String userEmail) {

        SolicitudEmpleador sol = solicitudEmpleadorRepo.findByIdConUbicaciones(solicitudId)
                .orElseThrow(() -> new NotFoundException("No se encontró la solicitud"));

        Usuario usuario = usuarioService.listarUsuarioPorEmail(userEmail);
        Usuario solicitante = sol.getUsuario();

        // Un administrador ve cualquier solicitud; los demás solo la suya.
        // Si no hay solicitante asociado, no hay propietario que autorice.
        if (!usuarioService.esAdmin(usuario) &&
                (solicitante == null || !Objects.equals(solicitante.getId(), usuario.getId()))) {

            throw new ForbiddenException("No tenes permisos");
        }

        return mapearSolicitud(sol, solicitante);
    }


    /**
     * Convierte la entidad en el detalle de respuesta. El usuario se incluye
     * solo si la solicitud tiene solicitante, y la foto se resuelve aquí para
     * no exponer la entidad Imagen.
     *
     * @param sol solicitud con usuario y ubicaciones ya cargadas
     * @param solicitante usuario asociado a la solicitud, puede ser {@code null}
     * @return detalle listo para la respuesta
     */
    private SolicitudEmpleadorResponseDTO mapearSolicitud(SolicitudEmpleador sol,
                                                          Usuario solicitante){

        SolicitudEmpleadorResponseDTO solicitud = new SolicitudEmpleadorResponseDTO();

        solicitud.setId(sol.getId());

        solicitud.setMotivo(sol.getMotivo());

        solicitud.setEstado(sol.getEstado());

        solicitud.setFechaSolicitud(sol.getFechaSolicitud());

        if (solicitante != null) {
            UsuarioResponseDTO user = new UsuarioResponseDTO(
                    solicitante.getId(), solicitante.getNombre(), solicitante.getApellido(),
                    solicitante.getEmail(), FotoPerfilUsuario.resolver(solicitante.getFotoPerfil()));
            solicitud.setUsuario(user);
        }

        // Las solicitudes históricas no tienen ubicaciones: se devuelve una
        // colección vacía en lugar de fallar.
        List<UbicacionSolicitudResponseDTO> ubicaciones = sol.getUbicaciones() == null
                ? List.of()
                : sol.getUbicaciones().stream()
                        .map(u -> new UbicacionSolicitudResponseDTO(
                                u.getId(), u.getDireccion(), u.getLatitud(),
                                u.getLongitud(), u.getGooglePlaceId()))
                        .toList();
        solicitud.setUbicaciones(ubicaciones);

        return solicitud;
    }


    /**
     * Aprueba una solicitud pendiente: otorga el rol EMPLEADOR al solicitante,
     * pasa la solicitud a APROBADA y notifica la resolución. El permiso de
     * administrador se comprueba en el controlador.
     *
     * @param solicitudId identificador de la solicitud
     * @throws NotFoundException si la solicitud no existe
     * @throws ConflictException si la solicitud ya estaba resuelta
     */
    @Transactional
    public void aprobarSolicitud(Integer solicitudId) {

        SolicitudEmpleador sol = listarSolicitudEmpleadorPorId(solicitudId);

        if (sol.getEstado() != EstadoSolicitud.PENDIENTE) {
            throw new ConflictException("Solo se pueden aprobar solicitudes pendientes");
        }

        // Este alta de rol es la consecuencia de negocio de la aprobación.
        Rol empleador = rolService.listarPorRol(ERol.EMPLEADOR);

        usuarioService.agregarRol(sol.getUsuario(), empleador);

        sol.setEstado(EstadoSolicitud.APROBADA);
        solicitudEmpleadorRepo.save(sol);

        notificacionEventosService.solicitudResuelta(sol, true);
    }


    /**
     * Rechaza una solicitud pendiente y notifica al solicitante. No cambia sus
     * roles; al quedar en RECHAZADA puede enviar una solicitud nueva.
     * El permiso de administrador se comprueba en el controlador.
     *
     * @param solicitudId identificador de la solicitud
     * @throws NotFoundException si la solicitud no existe
     * @throws ConflictException si la solicitud ya estaba resuelta
     */
    @Transactional
    public void rechazarSolicitud(Integer solicitudId) {

        SolicitudEmpleador sol = listarSolicitudEmpleadorPorId(solicitudId);

        if (sol.getEstado() != EstadoSolicitud.PENDIENTE) {
            throw new ConflictException("Solo se pueden rechazar solicitudes pendientes");
        }

        sol.setEstado(EstadoSolicitud.RECHAZADA);
        solicitudEmpleadorRepo.save(sol);

        notificacionEventosService.solicitudResuelta(sol, false);
    }


    /**
     * Busca la solicitud por id para aprobarla o rechazarla. No precarga
     * relaciones: estas operaciones solo necesitan el estado y el usuario.
     *
     * @param solicitudId identificador de la solicitud
     * @return la solicitud encontrada
     * @throws NotFoundException si no existe
     */
    private SolicitudEmpleador listarSolicitudEmpleadorPorId(Integer solicitudId) {

        return solicitudEmpleadorRepo.findParaResolver(solicitudId)
                .orElseThrow(() -> new NotFoundException("No se encontró la solicitud"));
    }


    /**
     * Convierte el filtro de estado recibido como texto. Vacío significa sin
     * filtro y se traduce a {@code null} para la consulta.
     *
     * @param estado texto del parámetro {@code estado}, puede ser {@code null}
     * @return el estado parseado, o {@code null} si no se filtra
     * @throws BadRequestException si el texto no es un estado conocido
     */
    private EstadoSolicitud parsearEstado(String estado) {
        if (estado == null || estado.isBlank()) {
            return null;
        }
        try {
            // Locale.ROOT evita que el locale del servidor altere la conversión.
            return EstadoSolicitud.valueOf(estado.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(
                    "Estado inválido. Los valores admitidos son PENDIENTE, APROBADA y RECHAZADA");
        }
    }


    /**
     * Parsea un parámetro numérico de paginación recibido como texto.
     *
     * @param valor texto del parámetro
     * @param nombreParametro nombre usado en el mensaje de error
     * @param valorPorDefecto valor devuelto si el parámetro está ausente
     * @return el entero parseado o el valor por defecto
     * @throws BadRequestException si el texto no es un entero
     */
    private int parsearNumero(String valor, String nombreParametro, int valorPorDefecto) {
        if (valor == null || valor.isBlank()) {
            return valorPorDefecto;
        }
        try {
            return Integer.parseInt(valor.trim());
        } catch (NumberFormatException e) {
            throw new BadRequestException(
                    "El parámetro " + nombreParametro + " debe ser un número entero");
        }
    }


    /**
     * Rechaza índices negativos y tamaños no positivos antes de construir el
     * {@code PageRequest}, que de otro modo fallaría con un error interno.
     *
     * @param pagina índice de página
     * @param tamano tamaño de página
     * @throws BadRequestException si la paginación no es válida
     */
    private void validarPaginacion(int pagina, int tamano) {
        if (pagina < 0) {
            throw new BadRequestException("El parámetro page no puede ser negativo");
        }
        if (tamano < 1) {
            throw new BadRequestException("El parámetro size debe ser mayor que 0");
        }
    }


    /**
     * Valida el motivo en el servicio además de la restricción del DTO, porque
     * este flujo también puede ser invocado sin pasar por la capa web.
     *
     * @param motivo justificación recibida
     * @throws BadRequestException si está vacío o fuera del rango de longitud
     */
    private void validarMotivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new BadRequestException("El motivo es obligatorio");
        }
        if (motivo.length() < MOTIVO_MINIMO || motivo.length() > MOTIVO_MAXIMO) {
            throw new BadRequestException(
                    "El motivo debe tener entre " + MOTIVO_MINIMO + " y "
                            + MOTIVO_MAXIMO + " caracteres");
        }
    }


    /**
     * Replica en el servicio las restricciones del DTO: entre 1 y 10 ubicaciones,
     * ninguna nula, incompleta, con coordenadas fuera de rango o con textos vacíos.
     *
     * @param ubicaciones ubicaciones propuestas
     * @throws BadRequestException si la lista o alguna ubicación no es válida
     */
    private void validarUbicaciones(List<UbicacionSolicitudDTO> ubicaciones) {
        if (ubicaciones == null || ubicaciones.isEmpty()) {
            throw new BadRequestException("Debe incluir al menos una ubicacion");
        }
        if (ubicaciones.size() > UBICACIONES_MAXIMAS) {
            throw new BadRequestException(
                    "Una solicitud puede incluir como maximo "
                            + UBICACIONES_MAXIMAS + " ubicaciones");
        }
        for (UbicacionSolicitudDTO ubicacion : ubicaciones) {
            if (ubicacion == null) {
                throw new BadRequestException("Hay una ubicacion incompleta");
            }
            if (ubicacion.getDireccion() == null || ubicacion.getDireccion().isBlank()) {
                throw new BadRequestException("La direccion de la ubicacion es obligatoria");
            }
            if (ubicacion.getDireccion().length() > DIRECCION_MAXIMA) {
                throw new BadRequestException("La direccion no puede superar los "
                        + DIRECCION_MAXIMA + " caracteres");
            }
            validarCoordenada(ubicacion.getLatitud(), -90, 90, "latitud");
            validarCoordenada(ubicacion.getLongitud(), -180, 180, "longitud");
            if (ubicacion.getGooglePlaceId() == null
                    || ubicacion.getGooglePlaceId().isBlank()) {
                throw new BadRequestException("El Google Place ID es obligatorio");
            }
            if (ubicacion.getGooglePlaceId().length() > PLACE_ID_MAXIMO) {
                throw new BadRequestException("El Google Place ID no puede superar los "
                        + PLACE_ID_MAXIMO + " caracteres");
            }
        }
    }


    /**
     * Comprueba que una coordenada sea finita y esté dentro del rango geográfico.
     *
     * @param valor coordenada a validar
     * @param minimo límite inferior inclusive
     * @param maximo límite superior inclusive
     * @param nombre nombre de la coordenada para el mensaje de error
     * @throws BadRequestException si es nula, NaN, infinita o está fuera de rango
     */
    private void validarCoordenada(Double valor, double minimo, double maximo, String nombre) {
        if (valor == null || Double.isNaN(valor) || Double.isInfinite(valor)
                || valor < minimo || valor > maximo) {
            throw new BadRequestException("La " + nombre + " debe estar entre "
                    + minimo + " y " + maximo);
        }
    }


}
