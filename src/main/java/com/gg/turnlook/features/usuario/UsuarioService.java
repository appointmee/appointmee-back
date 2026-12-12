package com.gg.turnlook.features.usuario;

import com.gg.turnlook.common.dto.PaginaDTO;
import com.gg.turnlook.common.util.DiasSemanaUtil;
import com.gg.turnlook.common.util.PaginacionUtil;

import com.gg.turnlook.auth.dto.LoginDTO;
import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.RegistroPendienteVerificacionException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.common.exception.UnauthorizedException;
import com.gg.turnlook.features.imagen.ImagenService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.resenia.ReseniaService.ResumenPuntuacion;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.dto.SucursalMiniDTO;
import com.gg.turnlook.features.turno.TurnoBajaService;
import com.gg.turnlook.features.usuario.FotoPerfilUsuario;
import com.gg.turnlook.features.usuario.dto.UsuarioCrearDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioEmailDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioMeDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioMiniAdminDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioModificarDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioPerfilResponseDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioResponseDTO;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import com.gg.turnlook.features.usuario.rol.RolService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;




/**
 * Coordina el ciclo de vida de las cuentas: alta con verificación de email,
 * baja lógica, perfiles, roles y revocación de sesiones. También concentra los
 * listados administrativos y la resolución de la foto de perfil.
 */
@Service
public class UsuarioService {


    // Los clientes del listado simple reciben solo la primera pagina; la
    // navegacion completa usa el endpoint paginado.
    private static final int LIMITE_USUARIOS_ADMIN = PaginacionUtil.TAMANO_PAGINA;


    private final UsuarioRepository usRepo;
    private final RolService rolService;
    private final ImagenService imagenService;
    private final ReseniaService reseniaService;
    private final PasswordEncoder passEncoder;
    private final com.gg.turnlook.auth.refresh.RefreshTokenRepository refreshTokens;
    private final com.gg.turnlook.auth.password.PasswordResetTokenRepository resetTokens;
    private final com.gg.turnlook.auth.BloqueoUsuario bloqueo;
    private final com.gg.turnlook.features.verificacion.VerificacionRepository verificaciones;
    private final TurnoBajaService turnoBajaService;


    public UsuarioService(UsuarioRepository usRepo, RolService rolService, ImagenService imagenService, ReseniaService reseniaService, PasswordEncoder passEncoder, com.gg.turnlook.auth.refresh.RefreshTokenRepository refreshTokens, com.gg.turnlook.auth.password.PasswordResetTokenRepository resetTokens, com.gg.turnlook.auth.BloqueoUsuario bloqueo, com.gg.turnlook.features.verificacion.VerificacionRepository verificaciones, TurnoBajaService turnoBajaService) {
        this.usRepo = usRepo;
        this.rolService = rolService;
        this.imagenService = imagenService;
        this.reseniaService = reseniaService;
        this.passEncoder = passEncoder;
        this.refreshTokens = refreshTokens;
        this.resetTokens = resetTokens;
        this.bloqueo = bloqueo;
        this.verificaciones = verificaciones;
        this.turnoBajaService = turnoBajaService;

    }



    /**
     * Valida las credenciales de una cuenta dada de baja, pero no la reactiva:
     * la revisión administrativa es obligatoria.
     *
     * @param login correo y contraseña de la cuenta
     * @throws UnauthorizedException si la cuenta no existe o la contraseña no coincide
     * @throws ForbiddenException siempre después de validar las credenciales
     */
    @org.springframework.transaction.annotation.Transactional
    public void recuperarCuenta(LoginDTO login) {

        Usuario usuario = usRepo.findByEmailAndActivoFalse(login.getEmail())
                .orElseThrow(() -> new UnauthorizedException("Credenciales incorrectas"));

        if (!passEncoder.matches(login.getPass(), usuario.getPassword())) {
            throw new UnauthorizedException("Credenciales incorrectas");
        }

        throw new ForbiddenException("La reactivación de cuentas deshabilitadas requiere revisión administrativa");
    }


    /**
     * @param u usuario del que se quieren los perfiles
     * @return nombres de los roles en formato {@link ERol}, sin cargar entidades extra
     */
    public Set<String> setRolesComoString(Usuario u) {
        return u.getRoles().stream()
                .map(r -> r.getRol().name())
                .collect(Collectors.toSet());
    }


    /**
     * Crea una cuenta con rol CLIENTE, contraseña codificada y foto opcional.
     * El correo se normaliza antes de comprobar la unicidad.
     *
     * @param u datos del alta
     * @return el usuario persistido
     * @throws RegistroPendienteVerificacionException si ya existe la cuenta con la
     *         misma contraseña y su email todavía no fue verificado
     * @throws ConflictException si el correo pertenece a otra cuenta
     */
    @org.springframework.transaction.annotation.Transactional
    public Usuario crearUsuario(UsuarioCrearDTO u) {

        u.setEmail(u.getEmail().trim().toLowerCase(java.util.Locale.ROOT));
        if (usRepo.existsByEmail(u.getEmail())) {
            // Solo informamos el estado pendiente tras comprobar la contraseña.
            Usuario existente = usRepo.findByEmailAndActivoTrue(u.getEmail()).orElse(null);
            if (existente != null && !existente.isEmailVerificado()
                    && passEncoder.matches(u.getPassword(), existente.getPassword())) {
                throw new RegistroPendienteVerificacionException();
            }
            throw new ConflictException("El email ingresado ya está en uso");
        }
        Rol rol = rolService.listarPorRol(ERol.CLIENTE);

        Usuario user = new Usuario(u.getNombre(), u.getApellido(), u.getEmail(),
                passEncoder.encode(u.getPassword()));

        user.getRoles().add(rol);
        user.setFotoPerfil(imagenService.crearFotoPerfil(u.getFotoUrl(), u.getFotoPublicId()));

        return usRepo.save(user);
    }


    /**
     * Da de baja a otro usuario: bloquea la fila, revoca sus tokens y cancela
     * sus turnos pendientes como empleado.
     *
     * @param userId usuario a dar de baja
     * @param userEmail correo del administrador que ejecuta la acción
     * @throws ConflictException si el administrador intenta eliminarse a sí mismo
     */
    @org.springframework.transaction.annotation.Transactional
    public void eliminarUsuario(Integer userId, String userEmail) {

        Usuario admin = listarUsuarioPorEmail(userEmail);

        if (Objects.equals(userId, admin.getId())) {
            throw new ConflictException("No podes eliminar tu cuenta siendo Administrador");
        }

        Usuario u = listarUsuarioPorId(userId);

        u = bloqueo.bloquear(u.getId());
        revocarSesiones(u);
        u.setActivo(false);

        usRepo.save(u);
        turnoBajaService.cancelarPorBajaEmpleado(u.getId());
    }


    /**
     * Reactiva una cuenta dada de baja. El bloqueo pesimista evita que otra
     * operación cambie el estado mientras se decide la reactivación.
     *
     * @param userId usuario a reactivar
     */
    @org.springframework.transaction.annotation.Transactional
    public void activarUsuario(Integer userId) {
        Usuario usuario = bloqueo.bloquear(userId);
        if (usuario.isActivo()) return;

        usuario.setActivo(true);
        usRepo.save(usuario);
    }


    /**
     * Baja voluntaria de la propia cuenta: revoca sesiones y cancela los turnos
     * pendientes del usuario como empleado.
     *
     * @param userEmail correo de la sesión autenticada
     */
    @org.springframework.transaction.annotation.Transactional
    public void borrarCuentaPropia(String userEmail) {

        Usuario usuario = listarUsuarioPorEmail(userEmail);

        usuario = bloqueo.bloquear(usuario.getId());
        revocarSesiones(usuario);
        usuario.setActivo(false);

        usRepo.save(usuario);
        turnoBajaService.cancelarPorBajaEmpleado(usuario.getId());
    }


    /**
     * Actualiza nombre, apellido y foto de un usuario. Solo el propio usuario o
     * un administrador pueden modificarlo. El correo y la contraseña se
     * rechazan porque tienen flujos dedicados con verificación y revocación.
     *
     * @param usuario campos a actualizar; los nulos se ignoran
     * @param userId usuario a modificar
     * @param userEmail correo de la sesión autenticada
     * @throws ForbiddenException si la sesión no es el usuario ni un administrador
     * @throws BadRequestException si se intenta enviar correo distinto o contraseña
     */
    @org.springframework.transaction.annotation.Transactional
    public void modificarUsuario(UsuarioModificarDTO usuario, Integer userId, String userEmail) {

        Usuario activo = listarUsuarioPorEmail(userEmail);

        Usuario user = bloqueo.bloquear(userId);

        if (!esAdmin(activo) &&
                !Objects.equals(activo.getId(), user.getId())) {
            throw new ForbiddenException("No tenes permisos");
        }

        if (usuario.getNombre() != null && !usuario.getNombre().isBlank()) user.setNombre(usuario.getNombre());

        if (usuario.getApellido() != null && !usuario.getApellido().isBlank()) user.setApellido(usuario.getApellido());

        if (usuario.getEmail() != null) usuario.setEmail(usuario.getEmail().trim().toLowerCase(java.util.Locale.ROOT));
        if (usuario.getEmail() != null && !usuario.getEmail().equals(user.getEmail())) {
            throw new com.gg.turnlook.common.exception.BadRequestException(
                    "Confirmá el cambio desde el correo nuevo en Ajustes");
        }

        if (usuario.getPassword() != null) {
            throw new com.gg.turnlook.common.exception.BadRequestException("Usá /auth/change-password para cambiar la contraseña");
        }

        if (usuario.getFotoUrl() != null && !usuario.getFotoUrl().isBlank()) {
            imagenService.cambiarFotoPerfilUsuario(user, usuario.getFotoUrl(), usuario.getFotoPublicId());
        }

        usRepo.save(user);
    }


    /**
     * Listado simple para administración: delega en el mismo filtrado sin
     * criterios y toma solo la primera página.
     *
     * @return usuarios proyectados para el listado administrativo
     */
    public List<UsuarioMiniAdminDTO> listarUsuarios() {
        return filtrarListaUsuarios(null, null, null, null, null);
    }


    /**
     * Consulta administrativa simple: filtros en base de datos y solo la
     * primera página.
     *
     * @param nombre coincidencia parcial opcional
     * @param apellido coincidencia parcial opcional
     * @param activo estado opcional
     * @param email coincidencia parcial opcional
     * @param rol nombre de {@link ERol}; vacío no filtra, cualquier otro valor inválido se rechaza
     * @return la primera página de usuarios proyectados
     * @throws BadRequestException si el rol no es válido
     */
    public List<UsuarioMiniAdminDTO> filtrarListaUsuarios(String nombre, String apellido,
                                                          Boolean activo, String email, String rol) {
        ERol filtroRol = parsearRol(rol);
        return mapearMiniAdmin(usRepo.buscarMiniAdmin(
                texto(nombre), texto(apellido), activo, texto(email),
                filtroRol != null, filtroRol,
                PageRequest.of(0, LIMITE_USUARIOS_ADMIN)));
    }

    /**
     * Listado administrativo completo: filtros, orden y conteo se resuelven en
     * la base de datos con la misma proyección que el listado simple.
     *
     * @param nombre coincidencia parcial opcional
     * @param apellido coincidencia parcial opcional
     * @param activo estado opcional
     * @param email coincidencia parcial opcional
     * @param rol nombre de {@link ERol}, opcional
     * @param pagina número de página, normalizado por {@link PaginacionUtil}
     * @return página con los usuarios y los metadatos de paginación
     * @throws BadRequestException si el rol no es válido
     */
    public PaginaDTO<UsuarioMiniAdminDTO> listarUsuariosPaginados(
            String nombre, String apellido, Boolean activo, String email, String rol, String pagina) {

        ERol filtroRol = parsearRol(rol);
        Page<Object[]> resultado = usRepo.buscarMiniAdminPagina(
                texto(nombre), texto(apellido), activo, texto(email),
                filtroRol != null, filtroRol,
                PageRequest.of(PaginacionUtil.pagina(pagina), PaginacionUtil.TAMANO_PAGINA));

        return new PaginaDTO<>(
                mapearMiniAdmin(resultado.getContent()),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                resultado.getNumber(),
                resultado.getSize());
    }

    /**
     * Normaliza un filtro de texto: nulo o vacío significa "sin filtro".
     *
     * @param valor valor recibido del cliente
     * @return el texto recortado o null
     */
    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    /**
     * Convierte el filtro de rol a {@link ERol}, sin distinción de mayúsculas.
     *
     * @param rol nombre del rol o null
     * @return el rol buscado o null si no se envió el filtro
     * @throws BadRequestException si el nombre no corresponde a un rol
     */
    private static ERol parsearRol(String rol) {
        String valor = texto(rol);
        if (valor == null) {
            return null;
        }
        try {
            return ERol.valueOf(valor.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Rol inválido");
        }
    }

    /**
     * Convierte las filas de la proyección administrativa en DTOs. La quinta
     * columna es la URL de la foto, resuelta con el placeholder si está vacía.
     *
     * @param filas filas [id, nombre, apellido, activo, urlFoto]
     * @return DTOs listos para el cliente
     */
    private List<UsuarioMiniAdminDTO> mapearMiniAdmin(List<Object[]> filas) {
        return filas.stream()
                .map(f -> new UsuarioMiniAdminDTO(
                        (Integer) f[0],
                        (String) f[1],
                        (String) f[2],
                        (Boolean) f[3],
                        FotoPerfilUsuario.resolver((String) f[4])))
                .toList();
    }


    /**
     * Busca un usuario activo por correo y devuelve solo sus datos públicos.
     *
     * @param email criterio de búsqueda
     * @return datos públicos del usuario
     * @throws NotFoundException si no hay un usuario activo con ese correo
     */
    public UsuarioResponseDTO listarUsuariosPorEmail(UsuarioEmailDTO email) {

        Usuario u = listarUsuarioPorEmail(email.getEmail());

        return new UsuarioResponseDTO(u.getId(), u.getNombre(), u.getApellido()
                , u.getEmail(), FotoPerfilUsuario.resolver(u.getFotoPerfil()));
    }


    /**
     * @param email correo del usuario activo buscado
     * @return el usuario con roles y foto cargados
     * @throws NotFoundException si no existe o está dado de baja
     */
    public Usuario listarUsuarioPorEmail(String email) {
        return usRepo.findByEmailAndActivoTrue(email).
                orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }


    /**
     * @param id identificador del usuario, activo o dado de baja
     * @return el usuario encontrado
     * @throws NotFoundException si el id no existe
     */
    public Usuario listarUsuarioPorId(Integer id) {
        return usRepo.findById(id).
                orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }


    /**
     * Variante para validaciones que necesitan los roles sin cargar el resto
     * de las relaciones del usuario.
     *
     * @param id identificador del usuario
     * @return el usuario con sus roles cargados
     * @throws NotFoundException si el id no existe
     */
    public Usuario listarUsuarioPorIdConRoles(Integer id) {
        return usRepo.findByIdConRoles(id).
                orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }


    /**
     * Muestra el perfil de un usuario solo al interesado o a un administrador.
     *
     * @param userId usuario cuyo perfil se consulta
     * @param userEmail correo de la sesión autenticada
     * @return perfil con roles, foto y sucursales activas
     * @throws ForbiddenException si la sesión no tiene permiso sobre ese perfil
     */
    public UsuarioPerfilResponseDTO verPerfilPorId(Integer userId, String userEmail) {

        Usuario activo = listarUsuarioPorEmail(userEmail);

        if (!esAdmin(activo) &&
                !Objects.equals(activo.getId(), userId)) {
            throw new ForbiddenException("No tenes permisos");
        }

        return mapearUsuario(userId);
    }


    /**
     * Arma el perfil a partir de una consulta que ya trae roles, foto,
     * sucursales, categoría y foto de cada sucursal. Las puntuaciones se
     * obtienen en una única consulta agrupada para evitar N+1.
     *
     * @param userId usuario del que se arma el perfil
     * @return perfil listo para el cliente
     * @throws NotFoundException si el usuario no existe
     */
    private UsuarioPerfilResponseDTO mapearUsuario(Integer userId) {
        Usuario u = usRepo.findByIdConPerfil(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        UsuarioPerfilResponseDTO uPerfil = new UsuarioPerfilResponseDTO();

        uPerfil.setId(u.getId());

        uPerfil.setNombre(u.getNombre());

        uPerfil.setApellido(u.getApellido());

        uPerfil.setEmail(u.getEmail());

        uPerfil.setFechaCreacion(u.getFechaCreacion());

        uPerfil.setRoles(setRolesComoString(u));

        uPerfil.setFotoPerfil(FotoPerfilUsuario.resolver(u.getFotoPerfil()));

        // Solo se exponen sucursales activas en las operaciones y vistas normales.
        List<Sucursal> sucursalesEmpleadoActivas = u.getSucursalesEmpleado().stream()
                .filter(Sucursal::isActivo)
                .toList();

        // Las puntuaciones de todas las sucursales del usuario en una sola
        // query, en vez de dos por sucursal.
        Map<Integer, ResumenPuntuacion> puntuaciones =
                reseniaService.getPuntuacionesSucursales(
                        sucursalesEmpleadoActivas.stream().map(Sucursal::getId).toList());

        uPerfil.setSucursalesEmpleado(sucursalesEmpleadoActivas.stream()
                .map(suc -> new SucursalMiniDTO(suc.getId(), suc.getNombre(),
                        suc.getCategoria().getCategoria().name(),
                        suc.getFotoPerfil() == null ? null : suc.getFotoPerfil().getFotoValida(),
                        puntuacionDe(puntuaciones.get(suc.getId())),
                        cantidadDe(puntuaciones.get(suc.getId())),
                        DiasSemanaUtil.aNombres(suc.getDiasApertura()),
                        suc.getLatitud(), suc.getLongitud(),
                        suc.isPermitePagoEnLocal())
                )
                .toList());

        return uPerfil;
    }


    /**
     * @param resumen resumen agregado de reseñas, o null si la sucursal no tiene
     * @return promedio con un decimal o null cuando no hay reseñas
     */
    private static Double puntuacionDe(ResumenPuntuacion resumen) {

        return resumen == null ? null : resumen.promedioConUnDecimal();
    }


    /**
     * @param resumen resumen agregado de reseñas, o null si la sucursal no tiene
     * @return cantidad de reseñas, 0 cuando no hay resumen
     */
    private static Long cantidadDe(ResumenPuntuacion resumen) {

        return resumen == null ? 0L : resumen.cantidad();
    }


    /**
     * Asigna un rol al usuario y persiste la relación en usuario_roles.
     *
     * @param usuario usuario receptor del rol
     * @param rol rol del catálogo a asignar
     */
    public void agregarRol(Usuario usuario, Rol rol) {

        usuario.getRoles().add(rol);

        usRepo.save(usuario);
    }


    /**
     * Quita la foto de perfil del usuario autenticado y borra el archivo de
     * Cloudinary si ninguna otra entidad lo referencia.
     *
     * @param userEmail correo de la sesión autenticada
     */
    public void eliminarFotoPerfil(String userEmail) {

        Usuario usuario = listarUsuarioPorEmail(userEmail);

        imagenService.eliminarFotoPerfilUsuario(usuario);
    }


    /**
     * @param userEmail correo de la sesión autenticada
     * @return identificador, roles y foto del usuario actual
     * @throws NotFoundException si el usuario no está activo
     */
    public UsuarioMeDTO getMe(String userEmail) {

        Usuario usuario = listarUsuarioPorEmail(userEmail);

        return new UsuarioMeDTO(usuario.getId(), setRolesComoString(usuario),
                FotoPerfilUsuario.resolver(usuario.getFotoPerfil()));
    }


    /**
     * Invalida todo acceso ya emitido para el usuario: sube la versión de
     * credenciales (la versión viaja en los JWT), revoca refresh y tokens de
     * restablecimiento y marca como usados los códigos de verificación.
     *
     * @param usuario usuario gestionado cuya sesión se revoca
     */
    void revocarSesiones(Usuario usuario) {
        usuario.setCredencialesVersion(usuario.getCredencialesVersion() + 1);
        refreshTokens.revocarPorUsuario(usuario.getId());
        resetTokens.revocarPorUsuario(usuario.getId());
        verificaciones.invalidarPorUsuario(usuario.getId(), java.time.Instant.now());
    }

    public List<Usuario> listarAdministradoresActivos() {
        return usRepo.findActivosPorRol(ERol.ADMINISTRADOR);
    }

    /**
     * @param usuario usuario cuyos roles se comprueban
     * @return true si tiene el rol ADMINISTRADOR
     */
    public boolean esAdmin(Usuario usuario) {
        Set<String> roles = setRolesComoString(usuario);
        return roles != null && roles.contains(ERol.ADMINISTRADOR.name());
    }


}



