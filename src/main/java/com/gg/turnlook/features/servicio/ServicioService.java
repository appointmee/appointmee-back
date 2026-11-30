package com.gg.turnlook.features.servicio;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.imagen.ImagenService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.resenia.ReseniaService.ResumenPuntuacion;
import com.gg.turnlook.features.servicio.dto.EmpleadoAsignacionServicioDTO;
import com.gg.turnlook.features.servicio.dto.ServicioAsignacionesActualizarDTO;
import com.gg.turnlook.features.servicio.dto.ServicioCrearDTO;
import com.gg.turnlook.features.servicio.dto.ServicioMiniDTO;
import com.gg.turnlook.features.servicio.dto.ServicioModificarDTO;
import com.gg.turnlook.features.servicio.dto.ServicioResponseDTO;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.dto.EmpleadoResponseDTO;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;



/**
 * Alta, modificación, baja lógica y consulta de servicios, además de la gestión
 * de los empleados habilitados para atenderlos. La vigencia del servicio y de
 * su sucursal condiciona los listados y las reservas.
 */
@Service
public class ServicioService {



    /** Repositorio de servicios y consultas de asignación. */
    private final ServicioRepository servRepo;
    /** Servicio de sucursales, usado para autorizar por pertenencia. */
    private final SucursalService sucService;
    /** Servicio de imágenes, usado al crear y cambiar la foto del servicio. */
    private final ImagenService imagenService;
    /** Servicio de reseñas, usado para las puntuaciones agregadas. */
    private final ReseniaService reseniaService;
    /** Repositorio de usuarios, usado para resolver empleados de la sucursal. */
    private final UsuarioRepository usuarioRepo;
    /** Repositorio de imágenes, usado para resolver fotos en lote. */
    private final com.gg.turnlook.features.imagen.ImagenRepository imagenRepo;
    /** Servicio de días laborables de la relación empleado-sucursal. */
    private final EmpleadoDiasLaborablesService diasLaborablesService;
    /** Servicio de cierres excepcionales de la sucursal. */
    private final CierreExcepcionalService cierreExcepcionalService;



    /**
     * Inicializa el servicio con sus colaboradores.
     *
     * @param servRepo repositorio de servicios
     * @param sucService servicio de sucursales
     * @param imagenService servicio de imágenes
     * @param reseniaService servicio de reseñas
     * @param usuarioRepo repositorio de usuarios
     * @param imagenRepo repositorio de imágenes
     * @param diasLaborablesService servicio de días laborables
     * @param cierreExcepcionalService servicio de cierres excepcionales
     */
    public ServicioService(ServicioRepository servRepo, SucursalService sucService, ImagenService imagenService, ReseniaService reseniaService, UsuarioRepository usuarioRepo, com.gg.turnlook.features.imagen.ImagenRepository imagenRepo, EmpleadoDiasLaborablesService diasLaborablesService, CierreExcepcionalService cierreExcepcionalService) {
        this.servRepo = servRepo;
        this.sucService = sucService;
        this.imagenService = imagenService;
        this.reseniaService = reseniaService;
        this.usuarioRepo = usuarioRepo;
        this.imagenRepo = imagenRepo;
        this.diasLaborablesService = diasLaborablesService;
        this.cierreExcepcionalService = cierreExcepcionalService;
    }



    /**
     * Crea un servicio activo en una sucursal del empleador autenticado. La
     * imagen se crea en el proveedor antes de persistir el servicio.
     *
     * @param servicio datos del formulario, validados por Bean Validation
     * @param userEmail email del empleador autenticado
     * @throws ForbiddenException si el usuario no pertenece a esa sucursal
     * @throws BadRequestException si la duración no es múltiplo de 30 minutos
     */
    public void crearServicio(ServicioCrearDTO servicio, String userEmail) {

        Sucursal sucursal = sucService.listarSucursalPorId(servicio.getSucursalId());

        // El rol EMPLEADOR del controlador no basta: se exige pertenecer a la
        // sucursal concreta a la que se quiere agregar el servicio.
        if(!sucService.enSucursal(userEmail, sucursal)){
            throw new ForbiddenException("No tenes permisos");
        }

        if(servicio.getDuracion() % 30 != 0){
            throw new BadRequestException("La duracion tiene que ser en intervalos de 30 minutos");
        }

        Servicio serv = new Servicio(
                servicio.getNombre(), servicio.getDescripcion(), servicio.getDuracion(),
                servicio.getPrecio(), sucursal
        );

        serv.setFotoPerfil(imagenService.crearFotoPerfil(servicio.getFotoUrl(), servicio.getFotoPublicId()));

        servRepo.save(serv);
    }


    /**
     * Aplica una modificación parcial: solo se sobrescriben los campos presentes
     * en el DTO. La foto se cambia solo cuando llega una URL no vacía.
     *
     * @param servicio campos a modificar; {@code null} significa sin cambio
     * @param servicioId identificador del servicio
     * @param userEmail email del empleador autenticado
     * @throws ForbiddenException si el usuario no pertenece a la sucursal del servicio
     * @throws BadRequestException si la duración resultante no es múltiplo de 30
     */
    public void modificarServicio(ServicioModificarDTO servicio, Integer servicioId,
                                  String userEmail) {

        Servicio servOld = listarServicioPorId(servicioId);

        if(!sucService.enSucursal(userEmail, servOld.getSucursal())){
            throw new ForbiddenException("No tenes permisos");
        }

        if (servicio.getNombre() != null) servOld.setNombre(servicio.getNombre());

        if (servicio.getDescripcion() != null) servOld.setDescripcion(servicio.getDescripcion());

        if (servicio.getDuracion() != null) servOld.setDuracion(servicio.getDuracion());

        if (servicio.getPrecio() != null) servOld.setPrecio(servicio.getPrecio());

        if(servOld.getDuracion() % 30 != 0){
            throw new BadRequestException("La duracion tiene que ser en intervalos de 30 minutos");
        }

        if(servicio.getFotoUrl() != null && !servicio.getFotoUrl().isBlank()){
            imagenService.cambiarFotoPerfilServicio(servOld, servicio.getFotoUrl(), servicio.getFotoPublicId());
        }

        servRepo.save(servOld);
    }


    /**
     * Da de baja un servicio lógicamente para conservar los turnos históricos.
     * Puede hacerlo el empleador de la sucursal o un administrador.
     *
     * @param servicioId identificador del servicio
     * @param empleadorEmail email del usuario autenticado
     * @param esAdministrador si el usuario tiene rol ADMINISTRADOR, en cuyo caso
     *        no se exige ser el empleador de la sucursal
     * @throws ForbiddenException si no hay permiso sobre la sucursal
     */
    public void eliminarServicio(Integer servicioId, String empleadorEmail, boolean esAdministrador) {

        Servicio servicio = listarServicioPorId(servicioId);

        if (!esAdministrador
                && !servicio.getSucursal().getEmpleador().getEmail().equals(empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        // Baja lógica: el servicio deja de aparecer en los listados, pero los
        // turnos ya registrados siguen referenciándolo.
        servicio.setActivo(false);

        servRepo.save(servicio);
    }


    /**
     * Devuelve entidades de todos los servicios activos, sin filtrar por
     * sucursal ni proyectar a DTO. Método heredado de una vista de administración
     * que hoy no tiene llamador.
     *
     * @return servicios vigentes
     */
    public List<Servicio> listarServicios() {
        return servRepo.findByActivoTrue();
    }


    /**
     * Lista los servicios activos de una sucursal activa con su puntuación
     * agregada. La existencia de la sucursal se valida antes de consultar.
     *
     * @param sucursalId identificador de la sucursal
     * @return resúmenes de servicios con foto y puntuaciones
     */
    public List<ServicioMiniDTO> listarServiciosSucursal(Integer sucursalId){

        sucService.listarSucursalPorId(sucursalId);  //validacion

        List<Servicio> servicios = servRepo.findBySucursalIdAndActivoTrue(sucursalId);

        // Las puntuaciones de todos los servicios en una sola consulta, en vez
        // de dos por servicio.
        Map<Integer, ResumenPuntuacion> puntuaciones =
                reseniaService.getPuntuacionesServicios(
                        servicios.stream().map(Servicio::getId).toList());

        return servicios.stream()
                .map(s -> new ServicioMiniDTO(s.getId(), s.getNombre(),
                        s.getDuracion(), s.getPrecio(), s.getDescripcion(),
                        s.getFotoPerfil() == null ? null : s.getFotoPerfil().getFotoValida(),
                        puntuacionDe(puntuaciones.get(s.getId())),
                        cantidadDe(puntuaciones.get(s.getId())))
                )
                .toList();
    }


    /**
     * Promedio con un decimal para el DTO, o {@code null} si no hay reseñas.
     *
     * @param resumen resumen agregado, puede ser {@code null}
     * @return promedio redondeado o {@code null}
     */
    private static Double puntuacionDe(ResumenPuntuacion resumen) {

        return resumen == null ? null : resumen.promedioConUnDecimal();
    }


    /**
     * Cantidad de reseñas para el DTO; cero si no hay resumen.
     *
     * @param resumen resumen agregado, puede ser {@code null}
     * @return cantidad de reseñas
     */
    private static Long cantidadDe(ResumenPuntuacion resumen) {

        return resumen == null ? 0L : resumen.cantidad();
    }


    /**
     * Detalle público de un servicio vigente de una sucursal vigente, con
     * puntuaciones y datos de la sucursal.
     *
     * @param idServicio identificador del servicio
     * @return detalle del servicio
     */
    public ServicioResponseDTO verServicioPorId(Integer idServicio) {
        // Consulta anterior a la optimización. Reemplazada por findByIdConDetalle.
        // return mapearServicio(listarServicioPorId(idServicio));
        Servicio servicio = servRepo.findByIdConDetalle(idServicio)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado"));
        return mapearServicio(servicio);
    }


    /**
     * Convierte el servicio en el DTO de detalle, resolviendo la URL de la foto,
     * las puntuaciones y los datos públicos de la sucursal.
     *
     * @param s servicio con foto, sucursal y categoría precargadas
     * @return detalle listo para la respuesta
     */
    private ServicioResponseDTO mapearServicio(Servicio s) {
        ServicioResponseDTO dto = new ServicioResponseDTO();

        dto.setId(s.getId());

        dto.setNombre(s.getNombre());

        dto.setDescripcion(s.getDescripcion());

        dto.setDuracion(s.getDuracion());

        dto.setPrecio(s.getPrecio());

        dto.setFotoPerfil(s.getFotoPerfil() == null ? null : s.getFotoPerfil().getFotoValida());

        // Consultas anteriores a la optimización. Reemplazadas por getPuntuacionesServicios.
        // dto.setPuntuacion(reseniaService.getPuntuacionPromedioServicio(s.getId()));
        // dto.setCantidadPuntuaciones(reseniaService.getPuntuacionesTotalesServicio(s.getId()));
        Map<Integer, ResumenPuntuacion> puntuaciones =
                reseniaService.getPuntuacionesServicios(List.of(s.getId()));
        dto.setPuntuacion(puntuacionDe(puntuaciones.get(s.getId())));
        dto.setCantidadPuntuaciones(cantidadDe(puntuaciones.get(s.getId())));

        dto.setNombreSucursal(s.getSucursal().getNombre());

        dto.setDireccionSucursal(s.getSucursal().getDireccion());

        dto.setCategoriaSucursal(s.getSucursal().getCategoria().getCategoria().name());

        return dto;
    }


    /**
     * Busca el servicio por id sin precargar relaciones. La usan las operaciones
     * de alta/modificación y la validación de reservas de TurnoService.
     *
     * @param servicioId identificador del servicio
     * @return el servicio encontrado, activo o dado de baja
     */
    public Servicio listarServicioPorId(Integer servicioId) {
        return servRepo.findById(servicioId).
                orElseThrow(() -> new NotFoundException("Servicio no encontrado"));
    }

    /**
     * Lista todos los empleados activos de la sucursal indicando cuáles están
     * habilitados para el servicio. La consulta de asignados trae solo ids para
     * marcar la lista, sin cargar entidades.
     *
     * @param servicioId identificador del servicio
     * @param empleadorEmail email del empleador autenticado
     * @return empleados de la sucursal con el indicador de asignación
     * @throws ForbiddenException si el empleador no pertenece a la sucursal
     */
    @Transactional(readOnly = true)
    public List<EmpleadoAsignacionServicioDTO> listarAsignacionesServicio(Integer servicioId, String empleadorEmail) {

        Servicio servicio = servRepo.findByIdConSucursalYEmpleador(servicioId)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado"));

        validarAccesoGestionAsignaciones(servicio, empleadorEmail);

        // Se consultan los ids asignados para marcar la lista completa de la
        // sucursal, incluidos los empleados que aún no están asignados.
        Set<Integer> asignados = new HashSet<>(servRepo.findIdsEmpleadosHabilitadosActivos(servicioId));

        return usuarioRepo.findActivosBySucursalId(servicio.getSucursal().getId()).stream()
                .map(u -> new EmpleadoAsignacionServicioDTO(
                        u.getId(), u.getNombre(), u.getApellido(), asignados.contains(u.getId())))
                .toList();
    }

    /**
     * Reemplaza el conjunto de empleados habilitados para el servicio por la
     * lista final enviada. Todos los ids deben corresponder a empleados activos
     * de la sucursal; los que no figuren quedan desasignados.
     *
     * @param servicioId identificador del servicio
     * @param dto lista final de ids de empleados
     * @param empleadorEmail email del empleador autenticado
     * @throws ForbiddenException si el empleador no pertenece a la sucursal
     * @throws BadRequestException si hay ids nulos o repetidos
     * @throws ConflictException si algún id no es empleado activo de la sucursal
     */
    @Transactional
    public void actualizarAsignacionesServicio(Integer servicioId,
                                               ServicioAsignacionesActualizarDTO dto,
                                               String empleadorEmail) {

        Servicio servicio = servRepo.findByIdConAsignaciones(servicioId)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado"));

        validarAccesoGestionAsignaciones(servicio, empleadorEmail);

        List<Integer> idsSolicitados = dto.getEmpleadosIds();
        // Se rechaza lo ambiguo antes de tocar la relación persistida.
        if (idsSolicitados.stream().anyMatch(Objects::isNull)) {
            throw new BadRequestException("La lista de empleados asignados contiene un identificador inválido");
        }

        Set<Integer> idsDeseados = new LinkedHashSet<>(idsSolicitados);
        if (idsDeseados.size() != idsSolicitados.size()) {
            throw new BadRequestException("La lista de empleados asignados contiene duplicados");
        }

        Map<Integer, Usuario> empleadosSucursal = usuarioRepo.findActivosBySucursalId(servicio.getSucursal().getId())
                .stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u, (a, b) -> a));

        // Un servicio no puede habilitar a alguien ajeno a su sucursal.
        for (Integer empleadoId : idsDeseados) {
            if (!empleadosSucursal.containsKey(empleadoId)) {
                throw new ConflictException("El empleado no pertenece a la sucursal del servicio");
            }
        }

        Set<Usuario> nuevosAsignados = idsDeseados.stream()
                .map(empleadosSucursal::get)
                .collect(Collectors.toCollection(HashSet::new));

        // Reemplazo controlado: afecta la disponibilidad futura, no los turnos
        // ya registrados ni su historial.
        servicio.getEmpleadosHabilitados().clear();
        servicio.getEmpleadosHabilitados().addAll(nuevosAsignados);
        servRepo.save(servicio);
    }

    /**
     * Variante sin fecha, usada por clientes que aún no envían ese filtro.
     *
     * @param servicioId identificador del servicio
     * @return empleados asignados que trabajan al menos un día
     */
    @Transactional(readOnly = true)
    public List<EmpleadoResponseDTO> listarEmpleadosHabilitadosParaReserva(Integer servicioId) {
        return listarEmpleadosHabilitadosParaReserva(servicioId, null);
    }

    /**
     * Empleados que pueden atender el servicio. Exige asignación activa al
     * servicio (SCRUM-373) y pertenencia a la sucursal. Sin fecha se descarta
     * solo a quienes no trabajan ningún día; con fecha se exige además que
     * trabajen ese día laborable y que la sucursal no esté cerrada.
     *
     * @param servicioId identificador del servicio
     * @param fecha fecha de la reserva, o {@code null} para el listado genérico
     * @return empleados disponibles con foto y puntuaciones
     */
    @Transactional(readOnly = true)
    public List<EmpleadoResponseDTO> listarEmpleadosHabilitadosParaReserva(
            Integer servicioId, LocalDate fecha) {
        Servicio servicio = servRepo.findByIdConSucursalYEmpleador(servicioId)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado"));

        Integer sucursalId = servicio.getSucursal().getId();
        // Un cierre excepcional prevalece sobre cualquier otro filtro.
        if (fecha != null && cierreExcepcionalService.estaCerrado(sucursalId, fecha)) {
            return List.of();
        }

        Set<Integer> asignados = new HashSet<>(servRepo.findIdsEmpleadosHabilitadosActivos(servicioId));
        // Sin asignaciones activas, no hay nadie que pueda atender el servicio.
        if (asignados.isEmpty()) {
            return List.of();
        }

        List<Usuario> asignadosActivos = usuarioRepo.findActivosBySucursalId(sucursalId).stream()
                .filter(u -> asignados.contains(u.getId()))
                .toList();

        // Las dos consultas filtran en lote para no hacer una por empleado.
        Set<Integer> conDiasLaborables = fecha == null
                ? diasLaborablesService.empleadosConAlgunDia(sucursalId,
                        asignadosActivos.stream().map(Usuario::getId).toList())
                : diasLaborablesService.empleadosQueTrabajanElDia(sucursalId,
                        asignadosActivos.stream().map(Usuario::getId).toList(),
                        fecha.getDayOfWeek());

        List<Usuario> empleados = asignadosActivos.stream()
                .filter(u -> conDiasLaborables.contains(u.getId()))
                .toList();

        if (empleados.isEmpty()) {
            return List.of();
        }

        // Fotos y puntuaciones se resuelven en lote para los empleados restantes.
        Map<Integer, com.gg.turnlook.features.imagen.Imagen> fotos = imagenesDe(new HashSet<>(empleados));
        Map<Integer, ResumenPuntuacion> puntuaciones = reseniaService.getPuntuacionesEmpleados(
                empleados.stream().map(Usuario::getId).toList(),
                servicio.getSucursal().getId());

        return empleados.stream()
                .map(emp -> new com.gg.turnlook.features.usuario.dto.EmpleadoResponseDTO(
                        emp.getId(), emp.getNombre(), emp.getApellido(),
                        com.gg.turnlook.features.usuario.FotoPerfilUsuario.resolver(fotos.get(emp.getId())),
                        puntuacionDe(puntuaciones.get(emp.getId())),
                        cantidadDe(puntuaciones.get(emp.getId()))))
                .toList();
    }

    /**
     * Comprueba que el email pertenezca al empleador de la sucursal del servicio.
     *
     * @param servicio servicio cuya sucursal se comprueba
     * @param empleadorEmail email del usuario autenticado
     * @throws ForbiddenException si no es el empleador de esa sucursal
     */
    private void validarAccesoGestionAsignaciones(Servicio servicio, String empleadorEmail) {
        if (!sucService.esEmpleadorAca(servicio.getSucursal(), empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
    }

    /**
     * Resuelve las fotos de perfil en una sola consulta. La relación es diferida,
     * por lo que se toma el id de la referencia y luego se cargan las imágenes;
     * los usuarios sin foto quedan fuera del mapa.
     *
     * @param usuarios empleados cuyas fotos se necesitan
     * @return imágenes indexadas por id de usuario
     */
    private Map<Integer, com.gg.turnlook.features.imagen.Imagen> imagenesDe(Set<Usuario> usuarios) {
        Map<Integer, Integer> fotoIdPorUsuario = new java.util.HashMap<>();
        List<Integer> ids = new java.util.ArrayList<>();

        for (Usuario usuario : usuarios) {
            com.gg.turnlook.features.imagen.Imagen foto = usuario.getFotoPerfil();
            if (foto == null || foto.getId() == null) {
                continue;
            }
            fotoIdPorUsuario.put(usuario.getId(), foto.getId());
            ids.add(foto.getId());
        }

        if (ids.isEmpty()) return Map.of();

        Map<Integer, com.gg.turnlook.features.imagen.Imagen> imagenesPorId = imagenRepo.findAllById(ids.stream().distinct().toList())
                .stream()
                .collect(Collectors.toMap(com.gg.turnlook.features.imagen.Imagen::getId, img -> img, (a, b) -> a));

        Map<Integer, com.gg.turnlook.features.imagen.Imagen> resultado = new java.util.HashMap<>();
        for (Map.Entry<Integer, Integer> entry : fotoIdPorUsuario.entrySet()) {
            com.gg.turnlook.features.imagen.Imagen imagen = imagenesPorId.get(entry.getValue());
            if (imagen != null) {
                resultado.put(entry.getKey(), imagen);
            }
        }

        return resultado;
    }

    /**
     * Indica si un empleado está habilitado para atender el servicio. TurnoService
     * lo exige al reservar y al consultar disponibilidad; la consulta comprueba
     * que servicio, sucursal y empleado estén activos.
     *
     * @param servicioId identificador del servicio
     * @param empleadoId identificador del empleado
     * @return {@code true} si existe la asignación activa
     */
    public boolean empleadoHabilitadoParaServicio(Integer servicioId, Integer empleadoId) {
        return servRepo.existeAsignacionActiva(servicioId, empleadoId);
    }


}


