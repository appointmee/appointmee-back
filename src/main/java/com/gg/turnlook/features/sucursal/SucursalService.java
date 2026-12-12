package com.gg.turnlook.features.sucursal;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.common.util.DiasSemanaUtil;
import com.gg.turnlook.features.imagen.Imagen;
import com.gg.turnlook.features.imagen.ImagenRepository;
import com.gg.turnlook.features.imagen.ImagenService;
import com.gg.turnlook.features.imagen.dto.ImagenDTO;
import com.gg.turnlook.features.imagen.dto.ImagenResponseDTO;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.resenia.ReseniaService.ResumenPuntuacion;
import com.gg.turnlook.features.solicitud.empleado.GestionEmpleadoService;
import com.gg.turnlook.features.turno.TurnoBajaService;
import com.gg.turnlook.features.sucursal.categoria.Categoria;
import com.gg.turnlook.features.sucursal.categoria.CategoriaRepository;
import com.gg.turnlook.features.sucursal.categoria.ECategoria;
import com.gg.turnlook.features.sucursal.dto.SucursalCrearDTO;
import com.gg.turnlook.features.sucursal.dto.SucursalMiniDTO;
import com.gg.turnlook.features.sucursal.dto.SucursalModificarDTO;
import com.gg.turnlook.features.sucursal.dto.SucursalResponseDTO;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesRepository;
import com.gg.turnlook.features.usuario.FotoPerfilUsuario;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.dto.EmpleadoResponseDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioEmailDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioMiniDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioResponseDTO;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import com.gg.turnlook.features.usuario.rol.RolService;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;





/**
 * Dueño de las operaciones de sucursal: altas y bajas lógicas, modificación,
 * imágenes, empleados y armado de los DTOs de listado y detalle. Centraliza
 * también la regla de ubicación (latitud, longitud y Place ID viajan juntos) y
 * la unicidad del Place ID entre sucursales activas.
 */
@Service
public class SucursalService {


    private final SucursalRepository sucRepo;
    private final CategoriaRepository catRepo;
    private final ImagenRepository imagenRepo;
    private final UsuarioService usuarioService;
    private final ImagenService imagenService;
    private final ReseniaService reseniaService;
    private final GestionEmpleadoService gestionEmpleadoService;
    private final RolService rolService;
    private final TurnoBajaService turnoBajaService;
    private final EmpleadoDiasLaborablesRepository diasLaborablesRepo;



    /**
     * @param sucRepo repositorio de sucursales y verificaciones de pertenencia
     * @param catRepo catálogo de categorías
     * @param imagenRepo acceso directo a imágenes para resolver las fotos de varios usuarios
     * @param usuarioService resolución de usuarios por email/id y roles
     * @param imagenService alta, reemplazo y listado de fotos
     * @param reseniaService agregación de puntuaciones en una sola consulta
     * @param gestionEmpleadoService envío de solicitudes de vinculación
     * @param rolService obtención del rol EMPLEADO
     * @param turnoBajaService cancelación de turnos por baja o desvinculación
     * @param diasLaborablesRepo limpieza de la configuración al desvincular
     */
    public SucursalService(SucursalRepository sucRepo, CategoriaRepository catRepo, ImagenRepository imagenRepo, UsuarioService usuarioService, ImagenService imagenService, ReseniaService reseniaService, GestionEmpleadoService gestionEmpleadoService, RolService rolService, TurnoBajaService turnoBajaService, EmpleadoDiasLaborablesRepository diasLaborablesRepo) {
        this.sucRepo = sucRepo;
        this.catRepo = catRepo;
        this.imagenRepo = imagenRepo;
        this.usuarioService = usuarioService;
        this.imagenService = imagenService;
        this.reseniaService = reseniaService;
        this.gestionEmpleadoService = gestionEmpleadoService;
        this.rolService = rolService;
        this.turnoBajaService = turnoBajaService;
        this.diasLaborablesRepo = diasLaborablesRepo;
    }


    /**
     * Catálogo persistido de categorías, con sus ids, para que el cliente
     * pueda enviar {@code categoriaId} en el alta y en el PATCH.
     *
     * @return todas las categorías disponibles
     */
    public java.util.List<com.gg.turnlook.features.sucursal.categoria.Categoria> listarCategoriasConId() {
        return catRepo.findAll();
    }

    /**
     * Comprueba pertenencia como empleador o empleado con una consulta en la base,
     * en vez de recorrer la colección lazy de empleados.
     *
     * @param userEmail email del usuario
     * @param sucursal sucursal ya cargada
     * @return {@code true} si administra o trabaja en la sucursal
     */
    public boolean enSucursal(String userEmail, Sucursal sucursal) {
        return sucRepo.contarUsuarioEnSucursal(sucursal.getId(), userEmail) > 0;
    }

    /**
     * Pertenencia actual del empleado asignado a un turno de esa sucursal. A
     * diferencia de {@link #enSucursal}, compara por id de empleado y consulta
     * la relación vigente en la tabla puente.
     *
     * @param sucursalId sucursal del turno
     * @param empleadoId empleado asignado
     * @return {@code false} si falta alguno de los ids o la asignación no existe
     */
    public boolean empleadoPertenece(Integer sucursalId, Integer empleadoId) {
        if (sucursalId == null || empleadoId == null) return false;
        return sucRepo.existeEmpleadoEnSucursal(sucursalId, empleadoId);
    }

    /**
     * Alta de sucursal. Valida el horario, la dirección y la unicidad del Place
     * ID antes de persistir; resuelve categoría y empleador, convierte los días
     * de apertura y crea la foto principal. La ubicación completa la exige el DTO.
     *
     * @param sucursal datos validados del alta
     * @param empleadorEmail email del principal autenticado
     * @throws BadRequestException si el cierre no es posterior a la apertura
     * @throws ConflictException si la dirección o el Place ID ya están en uso
     * @throws NotFoundException si no existe la categoría indicada
     */
    public void crearSucursal(SucursalCrearDTO sucursal, String empleadorEmail) {

        if (!sucursal.getHoraCierre().isAfter(sucursal.getHoraApertura())) {
            throw new BadRequestException("El horario de cierre tiene que ser posterior al de apertura");
        }

        if (sucRepo.existsByDireccionIgnoreCase(sucursal.getDireccion())) {
            throw new ConflictException("La direccion ingresada ya existe");
        }

        String googlePlaceId = normalizarPlaceId(sucursal.getGooglePlaceId());
        validarPlaceIdUnico(googlePlaceId, null);

        Categoria cat = catRepo.findById(sucursal.getCategoriaId()).
                orElseThrow(() -> new NotFoundException("No se encontró la categoria"));

        Usuario empleador = usuarioService.listarUsuarioPorEmail(empleadorEmail);

        Sucursal suc = new Sucursal(sucursal.getNombre(), sucursal.getDireccion(),
                sucursal.getTelefono(), sucursal.getDescripcion(),
                sucursal.getHoraApertura(), sucursal.getHoraCierre(),
                cat, empleador);

        suc.setDiasAperturaPorNombre(DiasSemanaUtil.aDias(sucursal.getDiasApertura()));

        suc.setLatitud(sucursal.getLatitud());
        suc.setLongitud(sucursal.getLongitud());
        suc.setGooglePlaceId(googlePlaceId);
        suc.setPermitePagoEnLocal(sucursal.isPermitePagoEnLocal());

        suc.setFotoPerfil(imagenService.crearFotoPerfil(sucursal.getFotoUrl(), sucursal.getFotoPublicId()));

        guardarConUnicidadDePlaceId(suc);
    }


    /**
     * PATCH parcial de una sucursal propia. Solo aplica los campos enviados. Si
     * se envía cualquier dato de ubicación se exigen los tres juntos; cambiar la
     * dirección de una sucursal que ya tenía ubicación también los exige. El
     * Place ID se valida contra las activas excepto la propia sucursal.
     *
     * @param sucursal campos a modificar; los nulos se ignoran
     * @param sucursalId sucursal a actualizar
     * @param empleadorEmail email del presunto empleador
     * @throws ForbiddenException si el usuario no administra la sucursal
     * @throws BadRequestException si la ubicación es parcial o el horario queda inválido
     * @throws ConflictException si la dirección o el Place ID pertenece a otra sucursal
     * @throws NotFoundException si no existe la categoría indicada
     */
    public void modificarSucursal(SucursalModificarDTO sucursal,
                                  Integer sucursalId, String empleadorEmail) {

        Sucursal suc = listarSucursalPorId(sucursalId);

        if (!suc.getEmpleador().getEmail().equals(empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        boolean latitudEnviada = sucursal.getLatitud() != null;
        boolean longitudEnviada = sucursal.getLongitud() != null;
        boolean placeIdEnviado = sucursal.getGooglePlaceId() != null;
        boolean ubicacionCompleta = latitudEnviada && longitudEnviada && placeIdEnviado
                && !sucursal.getGooglePlaceId().isBlank();

        if ((latitudEnviada || longitudEnviada || placeIdEnviado) && !ubicacionCompleta) {
            throw new BadRequestException("La ubicacion debe enviarse completa: latitud, longitud y Google Place ID");
        }

        boolean direccionCambia = sucursal.getDireccion() != null
                && !sucursal.getDireccion().equalsIgnoreCase(suc.getDireccion());

        if (direccionCambia && suc.tieneUbicacion() && !ubicacionCompleta) {
            throw new BadRequestException("Al cambiar la direccion de una sucursal con ubicacion "
                    + "debe enviar latitud, longitud y Google Place ID");
        }

        if (sucursal.getCategoriaId() != null) {
            Categoria cat = catRepo.findById(sucursal.getCategoriaId()).
                    orElseThrow(() -> new NotFoundException("No se encontró la categoria"));
            suc.setCategoria(cat);
        }

        if (sucursal.getNombre() != null) suc.setNombre(sucursal.getNombre());

        if (sucursal.getDireccion() != null &&
                !sucursal.getDireccion().equalsIgnoreCase(suc.getDireccion())) {
            if (sucRepo.existsByDireccionIgnoreCase(sucursal.getDireccion())) {
                throw new ConflictException("La direccion ingresada ya existe");
            }
            suc.setDireccion(sucursal.getDireccion());
        }

        if (sucursal.getTelefono() != null) suc.setTelefono(sucursal.getTelefono());

        if (sucursal.getDescripcion() != null) suc.setDescripcion(sucursal.getDescripcion());

        if (sucursal.getHoraApertura() != null) suc.setHoraApertura(sucursal.getHoraApertura());

        if (sucursal.getHoraCierre() != null) suc.setHoraCierre(sucursal.getHoraCierre());

        if (sucursal.getDiasApertura() != null) {
            suc.setDiasAperturaPorNombre(DiasSemanaUtil.aDias(sucursal.getDiasApertura()));
        }

        if (ubicacionCompleta) {
            String googlePlaceId = normalizarPlaceId(sucursal.getGooglePlaceId());
            if (!googlePlaceId.equals(suc.getGooglePlaceId())) {
                validarPlaceIdUnico(googlePlaceId, suc.getId());
            }
            suc.setLatitud(sucursal.getLatitud());
            suc.setLongitud(sucursal.getLongitud());
            suc.setGooglePlaceId(googlePlaceId);
        }

        if (sucursal.getPermitePagoEnLocal() != null) {
            suc.setPermitePagoEnLocal(sucursal.getPermitePagoEnLocal());
        }

        // Se valida al final porque el PATCH puede cambiar apertura y cierre en
        // dos campos distintos del mismo envío.
        if (!suc.getHoraCierre().isAfter(suc.getHoraApertura())) {
            throw new BadRequestException("El horario de cierre tiene que ser posterior al de apertura");
        }

        if (sucursal.getFotoUrl() != null && !sucursal.getFotoUrl().isBlank()) {
            imagenService.cambiarFotoPerfilSucursal(suc, sucursal.getFotoUrl(), sucursal.getFotoPublicId());
        }

        guardarConUnicidadDePlaceId(suc);
    }


    /**
     * Recorta los espacios del Place ID devuelto por Google. El índice parcial
     * de la base también compara con {@code btrim}; hacerlo aquí evita que un
     * mismo lugar se guarde dos veces con distinta cantidad de espacios.
     *
     * @param googlePlaceId valor recibido, o null
     * @return valor normalizado, o null
     */
    private static String normalizarPlaceId(String googlePlaceId) {
        return googlePlaceId == null ? null : googlePlaceId.trim();
    }

    /**
     * Rechaza un Place ID ya usado por otra sucursal activa. En el PATCH se
     * excluye la propia sucursal para permitir conservar el identificador.
     *
     * @param googlePlaceId Place ID ya normalizado
     * @param idExcluido id de la sucursal modificada, o null en el alta
     * @throws ConflictException si otra sucursal activa ya lo tiene asignado
     */
    private void validarPlaceIdUnico(String googlePlaceId, Integer idExcluido) {

        boolean existe = idExcluido == null
                ? sucRepo.existsByActivoTrueAndGooglePlaceId(googlePlaceId)
                : sucRepo.existsByActivoTrueAndGooglePlaceIdAndIdNot(googlePlaceId, idExcluido);

        if (existe) {
            throw new ConflictException("El Google Place ID ya esta asociado a otra sucursal");
        }
    }


    /**
     * Persiste la sucursal y traduce la violación del índice parcial de
     * PostgreSQL al mismo conflicto del chequeo previo. El índice es la última
     * defensa ante inserciones concurrentes; cualquier otra violación de
     * integridad se propaga sin disfrazarse de conflicto de Place ID.
     *
     * @param sucursal entidad gestionada a guardar
     * @throws ConflictException si la base rechaza el Place ID por duplicado
     */
    private void guardarConUnicidadDePlaceId(Sucursal sucursal) {
        try {
            sucRepo.save(sucursal);
        } catch (DataIntegrityViolationException e) {
            Throwable causa = e.getMostSpecificCause();
            String mensaje = causa.getMessage() == null
                    ? "" : causa.getMessage().toLowerCase(java.util.Locale.ROOT);
            if (mensaje.contains("google_place_id") || mensaje.contains("ux_sucursales_google_place_id")) {
                throw new ConflictException("El Google Place ID ya esta asociado a otra sucursal");
            }
            throw e;
        }
    }


    /**
     * Galería de la sucursal, restringida a su empleador.
     *
     * @param sucursalId sucursal consultada
     * @param empleadorEmail email del principal autenticado
     * @return imágenes de la galería
     * @throws ForbiddenException si el usuario no administra la sucursal
     */
    public List<ImagenResponseDTO> listarImagenesPorSucursal(Integer sucursalId,
                                                             String empleadorEmail) {

        Sucursal sucursal = listarSucursalPorId(sucursalId);

        if (!esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        return imagenService.listarImagenesPorSucursal(sucursal);
    }


    /**
     * Agrega URLs a la galería respetando el tope de cinco imágenes por
     * sucursal, contando las ya existentes.
     *
     * @param imagenes URLs y public ids a incorporar
     * @param sucursalId sucursal destino
     * @param empleadorEmail email del principal autenticado
     * @throws ConflictException si el total superaría cinco imágenes
     * @throws ForbiddenException si el usuario no administra la sucursal
     */
    public void agregarImagenes(ImagenDTO imagenes, Integer sucursalId,
                                String empleadorEmail) {

        Sucursal sucursal = listarSucursalPorId(sucursalId);

        if (!esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        long totalImagenes = imagenService.cuantasImagenesPorSucursal(sucursal);

        if (imagenes.getUrls().size() + totalImagenes > 5) {
            throw new ConflictException("Una sucursal no puede tener mas de 5 imagenes");
        }

        for (String imagen : imagenes.getUrls()) {
            imagenService.crearImagenSucursal(sucursal, imagen);
        }

    }

    /**
     * Sube una imagen a la galería de la sucursal, también con el límite de cinco.
     *
     * @param sucursalId sucursal destino
     * @param archivo archivo recibido en el multipart
     * @param empleadorEmail email del principal autenticado
     * @return imagen creada
     * @throws ConflictException si ya hay cinco imágenes
     * @throws ForbiddenException si el usuario no administra la sucursal
     */
    public ImagenResponseDTO subirImagen(Integer sucursalId, MultipartFile archivo,
                                         String empleadorEmail) {
        Sucursal sucursal = listarSucursalPorId(sucursalId);
        if (!esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
        if (imagenService.cuantasImagenesPorSucursal(sucursal) >= 5) {
            throw new ConflictException("Una sucursal no puede tener mas de 5 imagenes");
        }
        return imagenService.subirImagenSucursal(sucursal, archivo);
    }


    /**
     * Elimina una imagen de la galería tras comprobar que pertenece a la
     * sucursal indicada, no solo a cualquier sucursal del empleador.
     *
     * @param imagenId imagen a eliminar
     * @param sucursalId sucursal propietaria esperada
     * @param empleadorEmail email del principal autenticado
     * @throws ForbiddenException si no administra la sucursal o la imagen es de otra
     */
    public void eliminarImagen(Integer imagenId, Integer sucursalId,
                               String empleadorEmail) {

        Sucursal sucursal = listarSucursalPorId(sucursalId);

        if (!esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        Imagen img = imagenService.listarImagenPorId(imagenId);

        if (!Objects.equals(img.getSucursal().getId(), sucursal.getId())) {
            throw new ForbiddenException("La imagen no le corresponde a esta sucursal");
        }

        imagenService.eliminarImagen(img);
    }


    /**
     * Baja lógica desde el panel administrativo.
     *
     * @param sucursalId sucursal a inactivar
     */
    @Transactional
    public void eliminarSucursal(Integer sucursalId) {

        Sucursal sucursal = listarSucursalPorId(sucursalId);

        inactivarSucursal(sucursal);
    }


    /**
     * Baja lógica solicitada por el propio empleador.
     *
     * @param sucursalId sucursal a inactivar
     * @param empleadorEmail email del principal autenticado
     * @throws ForbiddenException si no administra la sucursal
     */
    @Transactional
    public void borrarSucursalPropia(Integer sucursalId, String empleadorEmail) {

        Sucursal sucursal = listarSucursalPorId(sucursalId);

        if (!esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        inactivarSucursal(sucursal);
    }


    /**
     * Ejecuta la baja lógica: conserva los datos y el historial, marca la
     * sucursal como inactiva y libera su Place ID para que otra pueda usarlo.
     * En la misma transacción cancela los turnos pendientes de la sucursal.
     *
     * @param sucursal entidad gestionada a inactivar
     */
    private void inactivarSucursal(Sucursal sucursal) {
        sucursal.setActivo(false);
        sucursal.setGooglePlaceId(null);
        sucRepo.save(sucursal);
        turnoBajaService.cancelarPorBajaSucursal(sucursal.getId());
    }


    /**
     * Listado general sin paginar, ordenado por el ranking 50/50.
     *
     * @return sucursales operativas como DTOs de listado
     */
    public List<SucursalMiniDTO> listarSucursales() {

        return mapearSucursalesMini(sucRepo.findOperativas(null, null));
    }

    /**
     * Mapea sucursales a DTOs y aplica el ranking. Las puntuaciones de todas se
     * traen en una sola consulta; categoría y foto ya vienen del EntityGraph del
     * repositorio, de modo que no hay consultas por sucursal.
     *
     * @param sucursales sucursales a mapear
     * @return DTOs ordenados por puntuación y popularidad
     */
    public List<SucursalMiniDTO> mapearSucursalesMini(List<Sucursal> sucursales) {

        return ordenarSucursalesPorPuntuacionYPopularidad(
                mapearSucursalesMiniEnOrdenRecibido(sucursales));
    }

    /**
     * Mapea trayendo las puntuaciones en una sola consulta, pero conserva el
     * orden recibido. Lo usan las secciones con un criterio propio (nuevas,
     * vistas recientes, demandadas) en lugar del ranking 50/50.
     *
     * @param sucursales sucursales en el orden que debe conservar el DTO
     * @return DTOs en el mismo orden, con foto y puntuaciones resueltas
     */
    public List<SucursalMiniDTO> mapearSucursalesMiniEnOrdenRecibido(
            List<Sucursal> sucursales) {

        Map<Integer, ResumenPuntuacion> puntuaciones =
                reseniaService.getPuntuacionesSucursales(
                        sucursales.stream().map(Sucursal::getId).toList());

        return new java.util.ArrayList<>(sucursales.stream()
                .map(suc -> new SucursalMiniDTO(
                        suc.getId(), suc.getNombre(),
                        suc.getCategoria().getCategoria().name(),
                        suc.getFotoPerfil() == null ? null : suc.getFotoPerfil().getFotoValida(),
                        puntuacionDe(puntuaciones.get(suc.getId())),
                        cantidadDe(puntuaciones.get(suc.getId())),
                        DiasSemanaUtil.aNombres(suc.getDiasApertura()),
                        suc.getLatitud(), suc.getLongitud(),
                        suc.isPermitePagoEnLocal())
                )
                .toList());
    }


    /**
     * Promedio con un decimal para el DTO; null si la sucursal no tiene reseñas.
     *
     * @param resumen agregación de puntuaciones, o null si no hay filas
     * @return promedio redondeado o null
     */
    private static Double puntuacionDe(ResumenPuntuacion resumen) {

        return resumen == null ? null : resumen.promedioConUnDecimal();
    }

    /**
     * Cantidad de reseñas para el DTO; las sucursales sin reseñas informan 0.
     *
     * @param resumen agregación de puntuaciones, o null si no hay filas
     * @return cantidad de reseñas, nunca null
     */
    private static Long cantidadDe(ResumenPuntuacion resumen) {

        return resumen == null ? 0L : resumen.cantidad();
    }


    /**
     * Ordena el listado combinando promedio y popularidad con pesos iguales.
     * Ambas métricas se normalizan dentro del propio listado: el promedio de la
     * escala 1-5 se convierte en (promedio - 1) / 4 y la cantidad se divide por
     * la mayor del listado; sin reseñas, cada métrica vale 0. El desempate va
     * por mayor promedio, mayor cantidad y, por último, id ascendente para que
     * el orden sea determinista. La ordenación se hace sobre la lista recibida.
     *
     * @param sucursales DTOs a ordenar
     * @return la misma lista ordenada
     */
    private List<SucursalMiniDTO> ordenarSucursalesPorPuntuacionYPopularidad(
            List<SucursalMiniDTO> sucursales) {

        long maxCantidad = sucursales.stream()
                .mapToLong(s -> s.getCantidadPuntuaciones() == null ? 0L : s.getCantidadPuntuaciones())
                .max()
                .orElse(0L);

        sucursales.sort(java.util.Comparator
                .comparingDouble((SucursalMiniDTO s) -> puntajeCombinadoSucursal(s, maxCantidad))
                .reversed()
                .thenComparing(java.util.Comparator.comparingDouble(
                        (SucursalMiniDTO s) -> puntuacionNormalizada(s)).reversed())
                .thenComparing(java.util.Comparator.comparingLong(
                        (SucursalMiniDTO s) -> cantidadSegura(s)).reversed())
                .thenComparing(SucursalMiniDTO::getId, java.util.Comparator.nullsLast(Integer::compareTo)));

        return sucursales;
    }


    /**
     * Pondera 50% puntuación normalizada y 50% popularidad relativa al máximo.
     *
     * @param sucursal DTO con puntuación y cantidad ya resueltas
     * @param maxCantidad mayor cantidad de reseñas del listado
     * @return puntaje combinado en el intervalo [0, 1]
     */
    private static double puntajeCombinadoSucursal(SucursalMiniDTO sucursal, long maxCantidad) {

        double puntuacionNorm = puntuacionNormalizada(sucursal);
        double popularidadNorm = maxCantidad > 0 ? (double) cantidadSegura(sucursal) / maxCantidad : 0.0;
        return 0.5 * puntuacionNorm + 0.5 * popularidadNorm;
    }

    /**
     * Lleva el promedio de 1-5 al intervalo 0-1. Exige cantidad positiva porque
     * un promedio ausente no debe otorgar puntaje.
     *
     * @param sucursal DTO a evaluar
     * @return promedio normalizado, o 0 si no hay reseñas
     */
    private static double puntuacionNormalizada(SucursalMiniDTO sucursal) {

        if (sucursal.getPuntuacion() == null || cantidadSegura(sucursal) == 0L) {
            return 0.0;
        }
        return (sucursal.getPuntuacion() - 1.0) / 4.0;
    }

    /**
     * Evita trabajar con null al contabilizar reseñas.
     *
     * @param sucursal DTO a evaluar
     * @return cantidad de reseñas, 0 si el DTO no la trae
     */
    private static long cantidadSegura(SucursalMiniDTO sucursal) {

        return sucursal.getCantidadPuntuaciones() == null ? 0L : sucursal.getCantidadPuntuaciones();
    }

    /**
     * Detalle de una sucursal activa. Usa la consulta con todas las relaciones
     * inicializadas para no pagar lazy loads durante el mapeo.
     *
     * @param id id de la sucursal
     * @return DTO completo
     * @throws NotFoundException si no existe o está inactiva
     */
    public SucursalResponseDTO verSucursalPorId(Integer id) {

        Sucursal sucursal = sucRepo.findByIdConDetalle(id)
                .orElseThrow(() -> new NotFoundException("No se encontró la sucursal"));

        return mapearSucursal(sucursal);
    }


    /**
     * Convierte la entidad ya cargada con detalle en el DTO de respuesta. Las
     * puntuaciones se obtienen con el agregador de reseñas y la galería se
     * resuelve directamente desde la sucursal, sin volver a buscarla.
     *
     * @param suc sucursal con categoría, foto, empleador y empleados cargados
     * @return DTO completo de la sucursal
     */
    private SucursalResponseDTO mapearSucursal(Sucursal suc) {

        SucursalResponseDTO dto = new SucursalResponseDTO();

        dto.setId(suc.getId());

        dto.setNombre(suc.getNombre());

        dto.setDireccion(suc.getDireccion());

        dto.setTelefono(suc.getTelefono());

        dto.setDescripcion(suc.getDescripcion());

        dto.setFechaCreacion(suc.getFechaCreacion());

        dto.setCategoria(suc.getCategoria().getCategoria().name());

        dto.setHoraApertura(suc.getHoraApertura());

        dto.setHoraCierre(suc.getHoraCierre());

        dto.setDiasApertura(DiasSemanaUtil.aNombres(suc.getDiasApertura()));

        dto.setFotoPerfil(suc.getFotoPerfil() == null ? null : suc.getFotoPerfil().getFotoValida());

        dto.setLatitud(suc.getLatitud());
        dto.setLongitud(suc.getLongitud());
        dto.setGooglePlaceId(suc.getGooglePlaceId());
        dto.setPermitePagoEnLocal(suc.isPermitePagoEnLocal());

        // Un único agregado de reseñas provee promedio y cantidad; antes se
        // hacían dos consultas separadas para el mismo detalle.
        Map<Integer, ResumenPuntuacion> puntuaciones =
                reseniaService.getPuntuacionesSucursales(List.of(suc.getId()));
        dto.setPuntuacion(puntuacionDe(puntuaciones.get(suc.getId())));
        dto.setCantidadPuntuaciones(cantidadDe(puntuaciones.get(suc.getId())));

        // Se reutiliza la sucursal del EntityGraph: el servicio de imágenes
        // recibe la entidad y no necesita validar permisos ni recargarla.
        List<ImagenResponseDTO> imagenes = imagenService.listarImagenesPorSucursal(suc);
        dto.setImagenes(imagenes);

        UsuarioMiniDTO empleador = new UsuarioMiniDTO(
                suc.getEmpleador().getNombre(),
                suc.getEmpleador().getApellido()
        );
        dto.setEmpleador(empleador);

        Set<UsuarioMiniDTO> empleadosDTO = suc.getEmpleados()
                .stream()
                .map(u -> new UsuarioMiniDTO(
                        u.getNombre(),
                        u.getApellido()
                ))
                .collect(Collectors.toSet());
        dto.setEmpleados(empleadosDTO);

        return dto;
    }


    /**
     * Listado general filtrado por categoría y/o nombre, con el mismo ranking
     * 50/50 que el listado sin filtros.
     *
     * @param categoria categoría opcional
     * @param nombre texto opcional; en blanco se trata como ausente
     * @return sucursales operativas que cumplen los filtros
     */
    public List<SucursalMiniDTO> filtrarListaSucursales(ECategoria categoria,
                                                        String nombre) {

        String nombreFiltro = (nombre == null || nombre.isBlank()) ? null : nombre;

        return mapearSucursalesMini(sucRepo.findOperativas(categoria, nombreFiltro));
    }


    /**
     * Sucursales activas donde el usuario es empleador o empleado.
     *
     * @param userEmail email del principal autenticado
     * @return sucursales propias como DTOs de listado
     */
    public List<SucursalMiniDTO> listarSucursalesPropias(String userEmail){

        return mapearSucursalesMini(sucRepo.findSucursalesDondeEsta(userEmail));
    }

    /**
     * Sucursales activas donde el usuario figura solo como empleado.
     *
     * @param userEmail email del principal autenticado
     * @return sucursales en las que trabaja como DTOs de listado
     */
    public List<SucursalMiniDTO> listarSucursalesComoEmpleado(String userEmail) {

        return mapearSucursalesMini(sucRepo.findSucursalesDondeEsEmpleado(userEmail));
    }

    /**
     * Carga una sucursal activa con su empleador inicializado, suficiente para
     * las validaciones de permisos sin recorrer la colección de empleados.
     *
     * @param id id de la sucursal
     * @return sucursal cargada
     * @throws NotFoundException si no existe o está inactiva
     */
    public Sucursal listarSucursalPorId(Integer id) {
        return sucRepo.findByIdConEmpleador(id).
                orElseThrow(() -> new NotFoundException("No se encontró la sucursal"));
    }


    /**
     * Empleados de la sucursal con datos para el selector de turnos: foto y
     * puntuación en esa sucursal.
     *
     * @param sucursalId sucursal consultada
     * @return empleados con foto y reseñas correspondientes a esa sucursal
     */
    public List<EmpleadoResponseDTO> verEmpleadosParaElegir(Integer sucursalId){

        Sucursal suc = listarSucursalPorId(sucursalId);

        Set<Usuario> empleados = suc.getEmpleados();

        // Fotos y puntuaciones se resuelven en una consulta cada una, en vez de
        // una por empleado para cada atributo.
        Map<Integer, Imagen> fotos = imagenesDe(empleados);

        Map<Integer, ResumenPuntuacion> puntuaciones =
                reseniaService.getPuntuacionesEmpleados(
                        empleados.stream().map(Usuario::getId).toList(),
                        suc.getId());

        return empleados.stream().
                map(emp -> new EmpleadoResponseDTO(
                        emp.getId(), emp.getNombre(), emp.getApellido(),
                        FotoPerfilUsuario.resolver(fotos.get(emp.getId())),
                        puntuacionDe(puntuaciones.get(emp.getId())),
                        cantidadDe(puntuaciones.get(emp.getId()))
                )).toList();
    }


    /**
     * Trae las fotos de perfil de varios usuarios en una sola consulta. El id de
     * la relación LAZY se lee sin inicializarla, por eso recorrer los usuarios
     * no dispara una consulta por foto.
     *
     * @param usuarios usuarios cuyas fotos se necesitan
     * @return mapa por id de usuario; omite a quienes no tienen imagen cargada
     */
    private Map<Integer, Imagen> imagenesDe(Set<Usuario> usuarios) {

        Map<Integer, Integer> fotoIdPorUsuario = new java.util.HashMap<>();
        List<Integer> ids = new java.util.ArrayList<>();

        for (Usuario usuario : usuarios) {
            Imagen foto = usuario.getFotoPerfil();
            if (foto == null || foto.getId() == null) {
                continue;
            }
            fotoIdPorUsuario.put(usuario.getId(), foto.getId());
            ids.add(foto.getId());
        }

        if (ids.isEmpty()) return Map.of();

        Map<Integer, Imagen> imagenesPorId = imagenRepo.findAllById(ids.stream().distinct().toList())
                .stream()
                .collect(Collectors.toMap(Imagen::getId, img -> img, (a, b) -> a));

        Map<Integer, Imagen> resultado = new java.util.HashMap<>();
        for (Map.Entry<Integer, Integer> entry : fotoIdPorUsuario.entrySet()) {
            Imagen imagen = imagenesPorId.get(entry.getValue());
            if (imagen != null) {
                resultado.put(entry.getKey(), imagen);
            }
        }

        return resultado;
    }


    /**
     * Empleados de la sucursal con email y foto, para el panel de administración.
     * Acceden el empleador de la sucursal o un administrador.
     *
     * @param sucursalId sucursal consultada
     * @param userEmail email del principal autenticado
     * @return empleados de la sucursal
     * @throws ForbiddenException si el usuario no tiene ninguno de esos roles
     */
    public Set<UsuarioResponseDTO> verEmpleados(Integer sucursalId, String userEmail) {

        Sucursal suc = listarSucursalPorId(sucursalId);

        Usuario usuario = usuarioService.listarUsuarioPorEmail(userEmail);

        if (!usuarioService.esAdmin(usuario) &&
                !esEmpleadorAca(suc, userEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        Set<Usuario> empleados = suc.getEmpleados();

        Map<Integer, Imagen> fotos = imagenesDe(empleados);

        return empleados.stream().
                map(u -> new UsuarioResponseDTO(u.getId(), u.getNombre(),
                        u.getApellido(), u.getEmail(),
                        FotoPerfilUsuario.resolver(fotos.get(u.getId()))))
                .collect(Collectors.toSet());
    }


    /**
     * Inicia el alta de un empleado enviando una solicitud; la vinculación no
     * se concreta hasta que el invitado la acepte.
     *
     * @param sucursalId sucursal destino
     * @param userEmail email del candidato
     * @param empleadorEmail email del empleador que invita
     * @throws BadRequestException si el empleador intenta agregarse a sí mismo
     * @throws ForbiddenException si no administra la sucursal
     * @throws ConflictException si el usuario ya es empleado
     */
    @Transactional
    public void agregarEmpleado(Integer sucursalId, UsuarioEmailDTO userEmail,
                                String empleadorEmail) {

        if(userEmail.getEmail().equals(empleadorEmail)){
            throw new BadRequestException("No te podes agregar a vos mismo como empleado");
        }

        Sucursal sucursal = listarSucursalPorId(sucursalId);

        if (!esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        Usuario empleado = usuarioService.listarUsuarioPorEmail(userEmail.getEmail());

        if(sucursal.getEmpleados().contains(empleado)){
            throw new ConflictException("El usuario ya es empleado de la sucursal");
        }

        gestionEmpleadoService.enviarSolicitud(empleado, sucursal);
    }


    /**
     * Desvincula a un empleado de la sucursal. En la misma transacción elimina
     * su configuración de días laborables —para que no herede la restricción en
     * una asignación futura— y cancela solo sus turnos de esta sucursal.
     *
     * @param sucursalId sucursal de la que se da de baja
     * @param empleadoId empleado a desvincular
     * @param empleadorEmail email del principal autenticado
     * @throws ForbiddenException si no administra la sucursal
     * @throws ConflictException si el usuario no era empleado de la sucursal
     */
    @Transactional
    public void eliminarEmpleado(Integer sucursalId, Integer empleadoId,
                                 String empleadorEmail) {

        Sucursal sucursal = listarSucursalPorId(sucursalId);

        if (!esEmpleadorAca(sucursal, empleadorEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }

        Usuario empleado = usuarioService.listarUsuarioPorId(empleadoId);

        if(!sucursal.getEmpleados().contains(empleado)){
            throw new ConflictException("El usuario no es empleado de la sucursal");
        }

        sucursal.getEmpleados().remove(empleado);

        sucRepo.save(sucursal);

        // La configuración de días de esta relación se elimina para que no
        // bloquee una asignación futura en otra sucursal.
        diasLaborablesRepo.findConfiguracion(sucursalId, empleadoId)
                .ifPresent(diasLaborablesRepo::delete);

        // La cancelación está acotada a esta sucursal: los turnos que el
        // empleado tenga en otras no se tocan.
        turnoBajaService.cancelarPorDesvinculacion(empleado.getId(), sucursal.getId());
    }


    /**
     * Agrega al empleador como empleado de su propia sucursal. Si todavía no
     * tiene el rol EMPLEADO, se lo incorpora antes de crear la vinculación.
     *
     * @param sucursalId sucursal en la que quiere trabajar
     * @param empleadorEmail email del principal autenticado
     * @throws ForbiddenException si no administra la sucursal
     * @throws ConflictException si ya estaba dado de alta como empleado
     */
    @Transactional
    public void convertirmeEnEmpleado(Integer sucursalId, String empleadorEmail){

        Sucursal suc = listarSucursalPorId(sucursalId);

        if(!esEmpleadorAca(suc, empleadorEmail)){
            throw new ForbiddenException("No tenes permisos");
        }

        Usuario empleador = usuarioService.listarUsuarioPorEmail(empleadorEmail);

        if(suc.getEmpleados().contains(empleador)){
            throw new ConflictException("Ya sos empleado en la sucursal");
        }

        Rol rolEmpleado = rolService.listarPorRol(ERol.EMPLEADO);

        if(!empleador.getRoles().contains(rolEmpleado)){
            usuarioService.agregarRol(empleador, rolEmpleado);
        }

        suc.getEmpleados().add(empleador);
        sucRepo.save(suc);
    }


    /**
     * Compara directamente el email del empleador ya cargado en la sucursal.
     * Se usa después de {@link #listarSucursalPorId}, que trae esa relación.
     *
     * @param sucursal sucursal con empleador inicializado
     * @param empleadorEmail email del principal autenticado
     * @return {@code true} si es el empleador de la sucursal
     */
    public boolean esEmpleadorAca(Sucursal sucursal, String empleadorEmail) {

        return sucursal.getEmpleador().getEmail().equals(empleadorEmail);
    }

    /**
     * Persiste una vinculación ya aceptada por el empleado. No revalida permisos
     * ni pertenencia: el solicitante ya resolvió la solicitud antes de llamar.
     *
     * @param empleadoNuevo usuario a agregar a la colección
     * @param sucursal sucursal gestionada a actualizar
     */
    public void guardarEmpleado(Usuario empleadoNuevo, Sucursal sucursal){

        sucursal.getEmpleados().add(empleadoNuevo);

        sucRepo.save(sucursal);
    }


}



