package com.gg.turnlook.features.sucursal;

import com.gg.turnlook.features.imagen.dto.ImagenDTO;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.sucursal.categoria.ECategoria;
import com.gg.turnlook.features.sucursal.dto.SucursalCrearDTO;
import com.gg.turnlook.features.sucursal.dto.SucursalModificarDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioEmailDTO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;




/**
 * API REST de sucursales: administración por el empleador, consultas públicas
 * y secciones del Home. Los permisos finos (pertenencia a la sucursal) se
 * verifican en el servicio; aquí solo se restringe el rol de acceso.
 */
@RestController
@RequestMapping("/sucursales")
@CrossOrigin(origins = "*")
public class SucursalController {


    private final SucursalService sucursalService;
    private final SucursalDescubrimientoService descubrimientoService;
    private final ReseniaService reseniaService;


    /**
     * @param sucursalService operaciones de sucursal y empleados
     * @param descubrimientoService recomendaciones y listados paginados
     * @param reseniaService consultas de reseñas de la sucursal
     */
    public SucursalController(SucursalService sucursalService,
                              SucursalDescubrimientoService descubrimientoService,
                              ReseniaService reseniaService) {
        this.sucursalService = sucursalService;
        this.descubrimientoService = descubrimientoService;
        this.reseniaService = reseniaService;
    }


    /**
     * Alta de sucursal para el empleador autenticado.
     *
     * @param sucursal datos validados del alta
     * @param empleadorEmail email del principal
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PostMapping("/crear")
    public ResponseEntity<?> crearSucursal(
            @Valid @RequestBody SucursalCrearDTO sucursal,
            @AuthenticationPrincipal String empleadorEmail) {

        sucursalService.crearSucursal(sucursal, empleadorEmail);
        return ResponseEntity.ok().body("Se creó la sucursal");
    }


    /**
     * Modificación parcial de una sucursal propia; la ubicación, si se envía,
     * debe venir completa.
     *
     * @param sucursalId sucursal a modificar
     * @param sucursal campos a aplicar
     * @param empleadorEmail email del principal
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PatchMapping("/modificar/{sucursalId}")
    public ResponseEntity<?> modificarSucursal(@PathVariable("sucursalId") Integer sucursalId,
                                               @Valid @RequestBody SucursalModificarDTO sucursal,
                                               @AuthenticationPrincipal String empleadorEmail) {

        sucursalService.modificarSucursal(sucursal, sucursalId, empleadorEmail);
        return ResponseEntity.ok().body("Se modificó la sucursal");
    }


    /**
     * Galería de imágenes de una sucursal, restringida a su empleador.
     *
     * @param sucursalId sucursal consultada
     * @param empleadorEmail email del principal
     * @return imágenes de la galería
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/{sucursalId}/imagenes")
    public ResponseEntity<?> verImagenesPorSucursal(
            @PathVariable("sucursalId") Integer sucursalId,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(sucursalService.listarImagenesPorSucursal(
                sucursalId, empleadorEmail));
    }


    /**
     * Agrega URLs a la galería, con un máximo de cinco imágenes por sucursal.
     *
     * @param sucursalId sucursal destino
     * @param imagenes URLs y public ids a agregar
     * @param empleadorEmail email del principal
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PostMapping("/{sucursalId}/agregar/imagenes")
    public ResponseEntity<?> agregarImagenes(@PathVariable("sucursalId") Integer sucursalId,
                                             @Valid @RequestBody ImagenDTO imagenes,
                                             @AuthenticationPrincipal String empleadorEmail) {

        sucursalService.agregarImagenes(imagenes, sucursalId, empleadorEmail);
        return ResponseEntity.ok().body("Se agregaron las imagenes a la sucursal");
    }

    /**
     * Sube una imagen al almacenamiento externo y la agrega a la galería.
     *
     * @param sucursalId sucursal destino
     * @param archivo archivo del multipart
     * @param empleadorEmail email del principal
     * @return imagen creada
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PostMapping("/{sucursalId}/imagenes/upload")
    public ResponseEntity<?> subirImagen(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam("file") MultipartFile archivo,
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok(sucursalService.subirImagen(sucursalId, archivo, empleadorEmail));
    }


    /**
     * Elimina una imagen verificando que pertenezca a la sucursal indicada.
     *
     * @param sucursalId sucursal propietaria esperada
     * @param imagenId imagen a eliminar
     * @param empleadorEmail email del principal
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @DeleteMapping("/{sucursalId}/eliminar/imagen/{imagenId}")
    public ResponseEntity<?> eliminarImagen(@PathVariable("sucursalId") Integer sucursalId,
                                            @PathVariable("imagenId") Integer imagenId,
                                            @AuthenticationPrincipal String empleadorEmail) {

        sucursalService.eliminarImagen(imagenId, sucursalId, empleadorEmail);
        return ResponseEntity.ok().body("Se eliminó la imagen de la sucursal");
    }


    /**
     * Baja lógica desde el panel administrativo; conserva los datos y los pagos.
     *
     * @param sucursalId sucursal a inactivar
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @DeleteMapping("/eliminar/{sucursalId}")
    public ResponseEntity<?> eliminarSucursal(@PathVariable("sucursalId") Integer sucursalId) {

        sucursalService.eliminarSucursal(sucursalId);
        return ResponseEntity.ok().body("Se eliminó la sucursal");
    }


    /**
     * Baja lógica de una sucursal propia, previa verificación de pertenencia.
     *
     * @param sucursalId sucursal a inactivar
     * @param empleadorEmail email del principal
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @DeleteMapping("/borrar-sucursal-propia/{sucursalId}")
    public ResponseEntity<?> borrarSucursalPropia(
            @PathVariable("sucursalId") Integer sucursalId,
            @AuthenticationPrincipal String empleadorEmail) {

        sucursalService.borrarSucursalPropia(sucursalId, empleadorEmail);
        return ResponseEntity.ok().body("Se eliminó la sucursal");
    }


    /**
     * Listado general sin paginar, con el ranking 50/50.
     *
     * @return sucursales operativas
     */
    @GetMapping("/listar")
    public ResponseEntity<?> listarSucursales() {

        return ResponseEntity.ok().body(sucursalService.listarSucursales());
    }

    /**
     * Listado general filtrado por categoría y/o nombre.
     *
     * @param categoria categoría opcional
     * @param nombre texto opcional
     * @return sucursales operativas que coinciden
     */
    @GetMapping("/listar/filtrar")
    public ResponseEntity<?> filtrarListaSucursales(
            @RequestParam(required = false) ECategoria categoria,
            @RequestParam(required = false) String nombre) {

        return ResponseEntity.ok().body(sucursalService.filtrarListaSucursales(categoria, nombre));
    }

    /**
     * Contrato paginado nuevo. El listado sin paginar conserva su respuesta en
     * array para los clientes existentes.
     *
     * @param categoria filtro opcional en texto
     * @param nombre filtro opcional por nombre
     * @param page número de página
     * @param size tamaño solicitado, validado aunque la página usa tamaño fijo
     * @return página con metadatos
     */
    @GetMapping("/listar/paginado")
    public ResponseEntity<?> listarSucursalesPaginadas(
            @RequestParam(required = false) String categoria,
            @RequestParam(required = false) String nombre,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {

        return ResponseEntity.ok().body(
                descubrimientoService.listarPaginado(nombre, categoria, page, size));
    }

    /**
     * Listado administrativo: filtros por nombre, categoría y búsqueda libre
     * (nombre/categoría/id) resueltos en la base.
     *
     * @param q búsqueda libre opcional
     * @param nombre filtro estricto opcional
     * @param categoria filtro opcional en texto
     * @param page número de página
     * @return página con metadatos
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @GetMapping("/listar/paginado/admin")
    public ResponseEntity<?> listarSucursalesPaginadasAdmin(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String nombre,
            @RequestParam(required = false) String categoria,
            @RequestParam(name = "page", defaultValue = "0") String page) {

        return ResponseEntity.ok().body(
                descubrimientoService.listarPaginadoAdmin(q, nombre, categoria, page));
    }

    /**
     * Secciones del Home. Las dos secciones personales llegan vacías para
     * usuarios anónimos o sin historial.
     *
     * @param email email del principal, o el marcador de anónimo
     * @return recomendaciones armadas por el servicio de descubrimiento
     */
    @GetMapping("/recomendaciones")
    public ResponseEntity<?> recomendaciones(@AuthenticationPrincipal String email) {

        return ResponseEntity.ok().body(descubrimientoService.obtenerRecomendaciones(email));
    }

    /**
     * Refresca la fecha de la última visita del usuario autenticado.
     *
     * @param sucursalId sucursal vista
     * @param email email del principal
     * @return mensaje de confirmación
     */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{sucursalId}/vistas")
    public ResponseEntity<?> registrarVisita(@PathVariable("sucursalId") Integer sucursalId,
                                             @AuthenticationPrincipal String email) {

        descubrimientoService.registrarVisita(sucursalId, email);
        return ResponseEntity.ok().body("Visita registrada");
    }


    /**
     * Sucursales activas donde el usuario es empleador o empleado.
     *
     * @param empleadorEmail email del principal
     * @return sucursales propias
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @GetMapping("/listar/propias")
    public ResponseEntity<?> listarSucursalesPropias(
            @AuthenticationPrincipal String empleadorEmail) {

        return ResponseEntity.ok().body(sucursalService.listarSucursalesPropias(empleadorEmail));
    }


    /**
     * Sucursales activas donde el usuario figura únicamente como empleado.
     *
     * @param empleadoEmail email del principal
     * @return sucursales en las que trabaja
     */
    @PreAuthorize("hasRole('EMPLEADO')")
    @GetMapping("/listar/como-empleado")
    public ResponseEntity<?> listarSucursalesComoEmpleado(
            @AuthenticationPrincipal String empleadoEmail) {

        return ResponseEntity.ok().body(sucursalService.listarSucursalesComoEmpleado(empleadoEmail));
    }


    /**
     * Detalle público de una sucursal activa, con imagen, empleador y empleados.
     *
     * @param sucursalId sucursal consultada
     * @return detalle de la sucursal
     */
    @GetMapping("/{sucursalId}")
    public ResponseEntity<?> sucursalPorId(@PathVariable("sucursalId") Integer sucursalId) {

        return ResponseEntity.ok().body(sucursalService.verSucursalPorId(sucursalId));
    }


    /**
     * Empleados de la sucursal con datos de contacto, para el panel de gestión.
     * El servicio exige empleador de esa sucursal o administrador.
     *
     * @param sucursalId sucursal consultada
     * @param userEmail email del principal
     * @return empleados de la sucursal
     */
    @PreAuthorize("hasAnyRole('EMPLEADOR','ADMINISTRADOR')")
    @GetMapping("/{sucursalId}/empleados")
    public ResponseEntity<?> empleadosPorSucursal(@PathVariable("sucursalId") Integer sucursalId,
                                                  @AuthenticationPrincipal String userEmail) {

        return ResponseEntity.ok().body(sucursalService.verEmpleados(sucursalId, userEmail));
    }


    /**
     * Envía una solicitud de vinculación a un usuario como empleado.
     *
     * @param sucursalId sucursal destino
     * @param userEmail email del candidato
     * @param empleadorEmail email del principal
     * @return mensaje de confirmación del envío
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PostMapping("/{sucursalId}/empleados/agregar")
    public ResponseEntity<?> agregarEmpleado(@PathVariable("sucursalId") Integer sucursalId,
                                             @Valid @RequestBody UsuarioEmailDTO userEmail,
                                             @AuthenticationPrincipal String empleadorEmail) {

        sucursalService.agregarEmpleado(sucursalId, userEmail, empleadorEmail);
        return ResponseEntity.ok().body("Se envió una solicitud al usuario");
    }


    /**
     * Desvincula a un empleado y cancela sus turnos de esa sucursal.
     *
     * @param sucursalId sucursal de la baja
     * @param empleadoId empleado a desvincular
     * @param empleadorEmail email del principal
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @DeleteMapping("/{sucursalId}/empleados/eliminar/{empleadoId}")
    public ResponseEntity<?> eliminarEmpleado(@PathVariable("sucursalId") Integer sucursalId,
                                              @PathVariable("empleadoId") Integer empleadoId,
                                              @AuthenticationPrincipal String empleadorEmail) {

        sucursalService.eliminarEmpleado(sucursalId, empleadoId, empleadorEmail);
        return ResponseEntity.ok().body("Se eliminó al empleado correctamente");
    }


    /**
     * Agrega al empleador como empleado de su propia sucursal, asignándole el
     * rol EMPLEADO si todavía no lo tiene.
     *
     * @param sucursalId sucursal en la que quiere trabajar
     * @param empleadorEmail email del principal autenticado
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('EMPLEADOR')")
    @PatchMapping("/{sucursalId}/convertirme-empleado")
    public ResponseEntity<?> convertirmeEnEmpleado(
            @PathVariable("sucursalId") Integer sucursalId,
            @AuthenticationPrincipal String empleadorEmail) {

        sucursalService.convertirmeEnEmpleado(sucursalId, empleadorEmail);
        return ResponseEntity.ok().body("Ahora sos empleado de la sucursal");
    }


    /**
     * Empleados habilitados para elegir al reservar un turno, con foto y
     * puntuación en esa sucursal.
     *
     * @param sucursalId sucursal consultada
     * @return empleados disponibles para el selector
     */
    @GetMapping("/{sucursalId}/elegir-empleado")
    public ResponseEntity<?> elegirEmpleado(@PathVariable("sucursalId") Integer sucursalId) {

        return ResponseEntity.ok().body(sucursalService.verEmpleadosParaElegir(sucursalId));
    }


    /**
     * Catálogo persistido con ids, para los formularios que envían
     * {@code categoriaId}.
     *
     * @return categorías con su identificador
     */
    @GetMapping("/categorias/detalle")
    public ResponseEntity<?> listarCategoriasDetalle() {
        return ResponseEntity.ok().body(sucursalService.listarCategoriasConId());
    }

    /**
     * Nombres del enum de categorías, sin los ids de la tabla.
     *
     * @return valores posibles de {@link ECategoria}
     */
    @GetMapping("/categorias")
    public ResponseEntity<?> listarCategorias() {

        return ResponseEntity.ok().body(ECategoria.values());
    }


    /**
     * Reseñas completas de una sucursal activa.
     *
     * @param sucursalId sucursal consultada
     * @return reseñas de la sucursal
     */
    @GetMapping("/{sucursalId}/resenias")
    public ResponseEntity<?> verResenias(@PathVariable("sucursalId") Integer sucursalId) {

        // La carga previa valida existencia y estado activo antes de consultar reseñas.
        sucursalService.listarSucursalPorId(sucursalId);
        return ResponseEntity.ok().body(reseniaService.getReseniasPorSucursal(sucursalId));
    }

    /**
     * Reseñas de una sucursal activa, de diez en diez, con metadatos de Spring Data.
     *
     * @param sucursalId sucursal consultada
     * @param page número de página, por defecto 0
     * @return página de reseñas
     */
    @GetMapping("/{sucursalId}/resenias/paginado")
    public ResponseEntity<?> verReseniasPaginadas(
            @PathVariable("sucursalId") Integer sucursalId,
            @RequestParam(name = "page", defaultValue = "0") String page) {

        sucursalService.listarSucursalPorId(sucursalId);
        return ResponseEntity.ok().body(
                reseniaService.listarReseniasPaginadas(sucursalId, page));
    }


}

