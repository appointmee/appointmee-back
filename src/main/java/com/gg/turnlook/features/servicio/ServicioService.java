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



@Service
public class ServicioService {



    private final ServicioRepository servRepo;
    private final SucursalService sucService;
    private final ImagenService imagenService;
    private final ReseniaService reseniaService;
    private final UsuarioRepository usuarioRepo;
    private final com.gg.turnlook.features.imagen.ImagenRepository imagenRepo;
    private final EmpleadoDiasLaborablesService diasLaborablesService;
    private final CierreExcepcionalService cierreExcepcionalService;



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



    /// METODOS



    public void crearServicio(ServicioCrearDTO servicio, String userEmail) {

        Sucursal sucursal = sucService.listarSucursalPorId(servicio.getSucursalId());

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


    public void eliminarServicio(Integer servicioId, String empleadorEmail, boolean esAdministrador) {

        Servicio servicio = listarServicioPorId(servicioId);

        if (!esAdministrador
                && !servicio.getSucursal().getEmpleador().getEmail().equals(empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        servicio.setActivo(false);

        servRepo.save(servicio);
    }


    // ESTE seria para admin dsp ver (sacar seguramente)
    public List<Servicio> listarServicios() {
        return servRepo.findByActivoTrue();
    }


    public List<ServicioMiniDTO> listarServiciosSucursal(Integer sucursalId){

        sucService.listarSucursalPorId(sucursalId);  //validacion

        List<Servicio> servicios = servRepo.findBySucursalIdAndActivoTrue(sucursalId);

        // Las puntuaciones de todos los servicios en una sola query, en vez de
        // dos por servicio.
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


    private static Double puntuacionDe(ResumenPuntuacion resumen) {

        return resumen == null ? null : resumen.promedioConUnDecimal();
    }


    private static Long cantidadDe(ResumenPuntuacion resumen) {

        return resumen == null ? 0L : resumen.cantidad();
    }


    public ServicioResponseDTO verServicioPorId(Integer idServicio) {
        // Consulta anterior a la optimización. Reemplazada por findByIdConDetalle.
        // return mapearServicio(listarServicioPorId(idServicio));
        Servicio servicio = servRepo.findByIdConDetalle(idServicio)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado"));
        return mapearServicio(servicio);
    }


    private ServicioResponseDTO mapearServicio(Servicio s) {
        ServicioResponseDTO dto = new ServicioResponseDTO();

        dto.setId(s.getId());

        dto.setNombre(s.getNombre());

        dto.setDescripcion(s.getDescripcion());

        dto.setDuracion(s.getDuracion());

        dto.setPrecio(s.getPrecio());

        dto.setFotoPerfil(s.getFotoPerfil() == null ? null : s.getFotoPerfil().getFotoValida());

        // Consulta anterior a la optimización. Reemplazada por getPuntuacionesServicios.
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


    public Servicio listarServicioPorId(Integer servicioId) {
        return servRepo.findById(servicioId).
                orElseThrow(() -> new NotFoundException("Servicio no encontrado"));
    }

    @Transactional(readOnly = true)
    public List<EmpleadoAsignacionServicioDTO> listarAsignacionesServicio(Integer servicioId, String empleadorEmail) {

        Servicio servicio = servRepo.findByIdConSucursalYEmpleador(servicioId)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado"));

        validarAccesoGestionAsignaciones(servicio, empleadorEmail);

        Set<Integer> asignados = new HashSet<>(servRepo.findIdsEmpleadosHabilitadosActivos(servicioId));

        return usuarioRepo.findActivosBySucursalId(servicio.getSucursal().getId()).stream()
                .map(u -> new EmpleadoAsignacionServicioDTO(
                        u.getId(), u.getNombre(), u.getApellido(), asignados.contains(u.getId())))
                .toList();
    }

    @Transactional
    public void actualizarAsignacionesServicio(Integer servicioId,
                                               ServicioAsignacionesActualizarDTO dto,
                                               String empleadorEmail) {

        Servicio servicio = servRepo.findByIdConAsignaciones(servicioId)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado"));

        validarAccesoGestionAsignaciones(servicio, empleadorEmail);

        List<Integer> idsSolicitados = dto.getEmpleadosIds();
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

        for (Integer empleadoId : idsDeseados) {
            if (!empleadosSucursal.containsKey(empleadoId)) {
                throw new ConflictException("El empleado no pertenece a la sucursal del servicio");
            }
        }

        Set<Usuario> nuevosAsignados = idsDeseados.stream()
                .map(empleadosSucursal::get)
                .collect(Collectors.toCollection(HashSet::new));

        // Reemplazo controlado: solo afecta asignaciones futuras/disponibilidad.
        // No toca turnos existentes ni su historial.
        servicio.getEmpleadosHabilitados().clear();
        servicio.getEmpleadosHabilitados().addAll(nuevosAsignados);
        servRepo.save(servicio);
    }

    @Transactional(readOnly = true)
    public List<EmpleadoResponseDTO> listarEmpleadosHabilitadosParaReserva(Integer servicioId) {
        return listarEmpleadosHabilitadosParaReserva(servicioId, null);
    }

    /// Con fecha se filtra ademas por dia laborable. Sin fecha se descarta
    /// unicamente a quienes no trabajan ningun dia (empleados nuevos).
    /// Se conserva el filtro SCRUM-373 de empleados asignados al servicio.

    @Transactional(readOnly = true)
    public List<EmpleadoResponseDTO> listarEmpleadosHabilitadosParaReserva(
            Integer servicioId, LocalDate fecha) {
        Servicio servicio = servRepo.findByIdConSucursalYEmpleador(servicioId)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado"));

        Integer sucursalId = servicio.getSucursal().getId();
        if (fecha != null && cierreExcepcionalService.estaCerrado(sucursalId, fecha)) {
            return List.of();
        }

        Set<Integer> asignados = new HashSet<>(servRepo.findIdsEmpleadosHabilitadosActivos(servicioId));
        if (asignados.isEmpty()) {
            return List.of();
        }

        List<Usuario> asignadosActivos = usuarioRepo.findActivosBySucursalId(sucursalId).stream()
                .filter(u -> asignados.contains(u.getId()))
                .toList();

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

    private void validarAccesoGestionAsignaciones(Servicio servicio, String empleadorEmail) {
        if (!sucService.esEmpleadorAca(servicio.getSucursal(), empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
    }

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

    public boolean empleadoHabilitadoParaServicio(Integer servicioId, Integer empleadoId) {
        return servRepo.existeAsignacionActiva(servicioId, empleadoId);
    }


}


