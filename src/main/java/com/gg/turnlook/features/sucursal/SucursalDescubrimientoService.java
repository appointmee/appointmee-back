package com.gg.turnlook.features.sucursal;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.util.PaginacionUtil;
import com.gg.turnlook.features.sucursal.categoria.ECategoria;
import com.gg.turnlook.features.sucursal.dto.PaginaSucursalesDTO;
import com.gg.turnlook.features.sucursal.dto.RecomendacionesSucursalesDTO;
import com.gg.turnlook.features.sucursal.dto.SucursalMiniDTO;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.TurnoRepository;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultas del Home (recomendaciones) y del listado paginado. Reutiliza el
 * ranking 50/50 y el mapeo de {@link SucursalService} para no duplicar la
 * clasificación ni la construcción de DTOs. Las secciones personales se dejan
 * vacías para el principal anónimo o sin historial.
 */
@Service
public class SucursalDescubrimientoService {

    /** Tope de resultados de cada sección del Home. */
    private static final int LIMITE_SECCION = 10;
    /** Adelanto del listado general que se muestra como acceso a la página completa. */
    private static final int LIMITE_VISTA_PREVIA = 4;
    /** Tamaño usado cuando el cliente no envía {@code size}. */
    private static final int TAMANO_PAGINA_DEFECTO = PaginacionUtil.TAMANO_PAGINA;
    /** Cota superior validada para {@code size}, aunque el listado usa tamaño fijo. */
    private static final int TAMANO_PAGINA_MAXIMO = 50;
    /** Spring resuelve el principal anónimo con este nombre, no con null. */
    private static final String USUARIO_ANONIMO = "anonymousUser";
    // Solo turnos confirmados o realizados cuentan como demanda o preferencia;
    // cancelados y rechazados no deben inclinar las recomendaciones.
    private static final Collection<EstadoTurno> ESTADOS_CONTABILIZADOS =
            List.of(EstadoTurno.CONFIRMADO, EstadoTurno.REALIZADO);

    private final SucursalRepository sucRepo;
    private final TurnoRepository turnoRepo;
    private final SucursalVisitaRepository visitaRepo;
    private final UsuarioService usuarioService;
    private final SucursalService sucursalService;

    /**
     * @param sucRepo repositorio de sucursales y consultas de ranking
     * @param turnoRepo agregaciones de demanda y preferencias por cliente
     * @param visitaRepo historial de sucursales vistas
     * @param usuarioService resolución del principal autenticado
     * @param sucursalService ranking y mapeo compartidos con los otros listados
     */
    public SucursalDescubrimientoService(SucursalRepository sucRepo,
                                         TurnoRepository turnoRepo,
                                         SucursalVisitaRepository visitaRepo,
                                         UsuarioService usuarioService,
                                         SucursalService sucursalService) {
        this.sucRepo = sucRepo;
        this.turnoRepo = turnoRepo;
        this.visitaRepo = visitaRepo;
        this.usuarioService = usuarioService;
        this.sucursalService = sucursalService;
    }

    /**
     * Arma todas las secciones del Home. El ranking se calcula sobre el pool
     * completo de sucursales operativas y recién después se corta el top de
     * cada sección, para que la normalización de popularidad coincida con el
     * listado general.
     *
     * @param email email del principal, o valores del usuario anónimo
     * @return secciones del Home; las personales son vacías si no hay historial
     */
    @Transactional(readOnly = true)
    public RecomendacionesSucursalesDTO obtenerRecomendaciones(String email) {
        // El algoritmo actual se ejecuta sobre el pool completo de sucursales
        // operativas; recién después se corta el top de cada sección. Así la
        // normalización de popularidad no cambia respecto del listado general.
        List<SucursalMiniDTO> rankeadas = sucursalService.listarSucursales();

        return new RecomendacionesSucursalesDTO(
                rankeadas.stream().limit(LIMITE_SECCION).toList(),
                masDemandadas(),
                nuevas(),
                vistasRecientes(email),
                paraVos(email, rankeadas),
                rankeadas.stream().limit(LIMITE_VISTA_PREVIA).toList());
    }

    /**
     * Sección por demanda: sucursales con más turnos confirmados o realizados
     * en los últimos 30 días. La consulta ya filtra sucursales operativas y
     * aplica el límite; el mapeo posterior solo respeta ese orden de ids.
     *
     * @return sucursales más demandadas
     */
    private List<SucursalMiniDTO> masDemandadas() {
        List<Object[]> filas = turnoRepo.contarTurnosRecientesPorSucursal(
                ESTADOS_CONTABILIZADOS,
                LocalDateTime.now().minusDays(30),
                PageRequest.of(0, LIMITE_SECCION));

        List<Integer> ids = filas.stream()
                .map(fila -> ((Number) fila[0]).intValue())
                .toList();

        return mapearEnOrdenDeIds(ids);
    }

    /**
     * Sección de altas recientes: operativas creadas en los últimos dos meses,
     * ordenadas por fecha de creación descendente en la consulta.
     *
     * @return sucursales nuevas, más recientes primero
     */
    private List<SucursalMiniDTO> nuevas() {
        List<Sucursal> sucursales = sucRepo.findOperativasNuevas(
                LocalDate.now().minusMonths(2),
                PageRequest.of(0, LIMITE_SECCION));

        return sucursalService.mapearSucursalesMiniEnOrdenRecibido(sucursales);
    }

    /**
     * Descarta tanto un email ausente o vacío como el marcador que Spring Data
     * usa para el principal anónimo.
     *
     * @param email valor del principal
     * @return {@code true} si corresponde a un usuario autenticado
     */
    private static boolean esUsuarioAutenticado(String email) {
        return email != null && !email.isBlank() && !USUARIO_ANONIMO.equals(email);
    }

    /**
     * Sección de sucursales vistas recientemente, limitada a operativas.
     * El repositorio conserva una fila por usuario y sucursal, actualizada en
     * cada visita, por lo que no hay duplicados en el historial.
     *
     * @param email email del principal
     * @return sucursales visitadas, vacías para usuarios anónimos
     */
    private List<SucursalMiniDTO> vistasRecientes(String email) {
        if (!esUsuarioAutenticado(email)) {
            return List.of();
        }

        Usuario usuario = usuarioService.listarUsuarioPorEmail(email);
        List<Sucursal> sucursales = visitaRepo.findSucursalesRecientesOperativas(
                usuario.getId(), PageRequest.of(0, LIMITE_SECCION));

        return sucursalService.mapearSucursalesMiniEnOrdenRecibido(sucursales);
    }

    /**
     * Registra o refresca la última visita del usuario a una sucursal. Como la
     * tabla tiene una restricción única por usuario y sucursal, una visita
     * repetida actualiza la fecha en lugar de insertar otra fila.
     *
     * @param sucursalId sucursal vista
     * @param email email del principal autenticado
     */
    @Transactional
    public void registrarVisita(Integer sucursalId, String email) {
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        Usuario usuario = usuarioService.listarUsuarioPorEmail(email);
        LocalDateTime ahora = LocalDateTime.now();

        visitaRepo.findByUsuarioIdAndSucursalId(usuario.getId(), sucursal.getId())
                .ifPresentOrElse(
                        visita -> {
                            visita.setFechaVisita(ahora);
                            visitaRepo.save(visita);
                        },
                        () -> visitaRepo.save(
                                new SucursalVisita(null, usuario, sucursal, ahora)));
    }

    /**
     * Prioriza las categorías según la frecuencia ponderada de turnos del
     * cliente en el último semestre (turnos recientes valen más) y, dentro de
     * cada categoría, conserva el ranking 50/50 recibido. Excluye sucursales ya
     * reservadas por el cliente y devuelve vacío si no hay preferencias.
     *
     * @param email email del principal
     * @param rankeadas listado general ya ordenado
     * @return hasta diez sugerencias para el usuario
     */
    private List<SucursalMiniDTO> paraVos(String email,
                                          List<SucursalMiniDTO> rankeadas) {
        if (!esUsuarioAutenticado(email)) {
            return List.of();
        }

        LocalDateTime ahora = LocalDateTime.now();
        List<Object[]> filas = turnoRepo.puntuarCategoriasPorCliente(
                email, ESTADOS_CONTABILIZADOS,
                ahora.minusDays(30), ahora.minusDays(90), ahora.minusMonths(6));

        Set<ECategoria> categoriasPreferidas = filas.stream()
                .map(fila -> fila[0])
                .filter(Objects::nonNull)
                .map(valor -> valor instanceof ECategoria categoria
                        ? categoria
                        : ECategoria.valueOf(valor.toString().toUpperCase(Locale.ROOT)))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (categoriasPreferidas.isEmpty()) {
            return List.of();
        }

        Set<Integer> yaReservadas = new HashSet<>(turnoRepo
                .findSucursalesYaReservadasPorCliente(email, ESTADOS_CONTABILIZADOS));

        // Lista ya ordenada con el algoritmo 50/50 existente. Se filtra por
        // categoría sin recalcular la puntuación para no duplicar la fórmula.
        List<SucursalMiniDTO> resultado = new ArrayList<>();

        for (ECategoria categoria : categoriasPreferidas) {
            for (SucursalMiniDTO sucursal : rankeadas) {
                if (resultado.size() == LIMITE_SECCION) {
                    break;
                }
                if (categoria.name().equals(sucursal.getCategoria())
                        && !yaReservadas.contains(sucursal.getId())) {
                    resultado.add(sucursal);
                }
            }
            if (resultado.size() == LIMITE_SECCION) {
                break;
            }
        }

        return resultado;
    }

    /**
     * Listado paginado: la SQL de ranking resuelve orden, desplazamiento y
     * límite; después se cargan las entidades de la página y se conserva ese
     * orden. El parámetro {@code size} se valida pero el tamaño es fijo.
     *
     * @param nombre filtro opcional por nombre
     * @param categoria filtro opcional por categoría, en texto
     * @param page número de página, por defecto 0
     * @param size tamaño solicitado, comprendido entre 1 y 50
     * @return página de DTOs con metadatos de Spring Data
     * @throws BadRequestException si la categoría, page o size no son válidos
     */
    @Transactional(readOnly = true)
    public PaginaSucursalesDTO listarPaginado(String nombre, String categoria,
                                              String page, String size) {
        ECategoria filtroCategoria = parsearCategoria(categoria);
        String filtroNombre = nombre == null || nombre.isBlank() ? null : nombre.trim();
        int numeroPagina = parsearNumero(page, "page", 0);
        int tamanoSolicitado = parsearNumero(size, "size", TAMANO_PAGINA_DEFECTO);

        validarPaginacion(numeroPagina, tamanoSolicitado);

        // Tamaño fijo de esta historia: el cliente puede pedir páginas, no
        // cambiar cuántos registros trae cada una.
        PageRequest pagina = PageRequest.of(numeroPagina, PaginacionUtil.TAMANO_PAGINA);
        List<Integer> ids = sucRepo.findIdsOperativasOrdenadasPorRanking(
                filtroCategoria == null ? null : filtroCategoria.name(),
                filtroNombre,
                pagina);
        long total = sucRepo.contarOperativas(filtroCategoria, filtroNombre);

        PageImpl<SucursalMiniDTO> resultado = new PageImpl<>(
                mapearEnOrdenDeIds(ids), pagina, total);

        return new PaginaSucursalesDTO(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                resultado.getNumber(),
                resultado.getSize());
    }

    /**
     * Listado administrativo con solo búsqueda libre.
     *
     * @param termino texto libre opcional
     * @param page número de página
     * @return página con metadatos
     */
    @Transactional(readOnly = true)
    public PaginaSucursalesDTO listarPaginadoAdmin(String termino, String page) {
        return listarPaginadoAdmin(termino, null, null, page);
    }

    /**
     * Mantiene la búsqueda libre por nombre/categoría/id y agrega filtros
     * explícitos por nombre y categoría, que se combinan entre sí. El total se
     * cuenta con los mismos filtros que la consulta de contenido.
     *
     * @param termino búsqueda libre opcional
     * @param nombre filtro estricto opcional por nombre
     * @param categoria filtro opcional por categoría, en texto
     * @param page número de página
     * @return página con metadatos
     * @throws BadRequestException si la categoría no es válida
     */
    @Transactional(readOnly = true)
    public PaginaSucursalesDTO listarPaginadoAdmin(String termino, String nombre,
                                                   String categoria, String page) {
        ECategoria filtroCategoria = parsearCategoria(categoria);
        String filtroNombre = nombre == null || nombre.isBlank() ? null : nombre.trim();
        PageRequest pagina = PageRequest.of(
                PaginacionUtil.pagina(page), PaginacionUtil.TAMANO_PAGINA);

        List<Integer> ids = sucRepo.findIdsOperativasParaAdmin(
                termino, filtroNombre,
                filtroCategoria == null ? null : filtroCategoria.name(), pagina);
        long total = sucRepo.contarOperativasParaAdmin(termino, filtroNombre, filtroCategoria);

        return new PaginaSucursalesDTO(
                mapearEnOrdenDeIds(ids), total,
                (int) Math.ceil((double) total / PaginacionUtil.TAMANO_PAGINA),
                pagina.getPageNumber(), pagina.getPageSize());
    }

    /**
     * Carga las entidades de una página ya ordenada por la base y las mapea en
     * ese mismo orden. La consulta de ids y la de entidades son dos pasos; el
     * repositorio trae categoría y foto para no recurrir a lazy loads.
     *
     * @param ids ids en el orden devuelto por el ranking
     * @return DTOs en ese orden; los ids sin entidad se omiten
     */
    private List<SucursalMiniDTO> mapearEnOrdenDeIds(List<Integer> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }

        Map<Integer, Sucursal> porId = sucRepo.findByIdsConCategoriaYFoto(ids).stream()
                .collect(Collectors.toMap(Sucursal::getId, Function.identity(), (a, b) -> a));

        List<Sucursal> ordenadas = ids.stream()
                .map(porId::get)
                .filter(Objects::nonNull)
                .toList();

        return sucursalService.mapearSucursalesMiniEnOrdenRecibido(ordenadas);
    }

    /**
     * Convierte el texto de la query al enum, ignorando caso y espacios.
     *
     * @param categoria texto recibido, o null/vacío
     * @return categoría, o null si el filtro está ausente
     * @throws BadRequestException si el texto no corresponde a una categoría
     */
    private ECategoria parsearCategoria(String categoria) {
        if (categoria == null || categoria.isBlank()) {
            return null;
        }
        try {
            return ECategoria.valueOf(categoria.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Categoría inválida");
        }
    }

    /**
     * Parsea un parámetro numérico de la query, con valor por defecto cuando
     * está ausente.
     *
     * @param valor texto recibido
     * @param nombreParametro nombre usado en el mensaje de error
     * @param defecto valor cuando no se envía el parámetro
     * @return entero parseado
     * @throws BadRequestException si el texto no es un entero
     */
    private int parsearNumero(String valor, String nombreParametro, int defecto) {
        if (valor == null || valor.isBlank()) {
            return defecto;
        }
        try {
            return Integer.parseInt(valor.trim());
        } catch (NumberFormatException e) {
            throw new BadRequestException(
                    "El parámetro " + nombreParametro + " debe ser un número entero");
        }
    }

    /**
     * Valida los límites de paginación antes de construir el PageRequest.
     *
     * @param pagina número de página, no negativo
     * @param tamano tamaño solicitado, entre 1 y el máximo permitido
     * @throws BadRequestException si alguno está fuera de rango
     */
    private void validarPaginacion(int pagina, int tamano) {
        if (pagina < 0) {
            throw new BadRequestException("El parámetro page no puede ser negativo");
        }
        if (tamano < 1 || tamano > TAMANO_PAGINA_MAXIMO) {
            throw new BadRequestException(
                    "El parámetro size debe estar entre 1 y " + TAMANO_PAGINA_MAXIMO);
        }
    }

}
