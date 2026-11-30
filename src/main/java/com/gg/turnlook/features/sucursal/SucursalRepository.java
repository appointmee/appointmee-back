package com.gg.turnlook.features.sucursal;

import com.gg.turnlook.features.sucursal.categoria.ECategoria;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;





/**
 * Acceso a sucursales. Además del CRUD derivado, concentra los listados públicos
 * y administrativos, el ranking por reseñas y las verificaciones de pertenencia.
 * "Operativa" significa activa y con al menos un servicio activo que tenga un
 * empleado habilitado: esa condición se resuelve siempre con EXISTS para no
 * multiplicar filas por las colecciones ni cargarlas.
 */
public interface SucursalRepository extends JpaRepository<Sucursal, Integer> {

    /**
     * Altas acotadas por fecha, con el estado de cada sucursal. La proyección
     * evita cargar entidades para un informe que solo necesita dos columnas.
     *
     * @param desde fecha inicial inclusiva
     * @param hasta fecha final inclusiva
     * @return filas {@code [fechaCreacion, activo]} ordenadas por fecha
     */
    @Query("""
            SELECT s.fechaCreacion, s.activo
            FROM Sucursal s
            WHERE s.fechaCreacion >= :desde AND s.fechaCreacion <= :hasta
            ORDER BY s.fechaCreacion
            """)
    List<Object[]> findAltasPorFecha(@Param("desde") LocalDate desde,
                                     @Param("hasta") LocalDate hasta);

    /**
     * Agregación de sucursales agrupadas por estado.
     *
     * @return filas {@code [activo, cantidad]}, una por cada valor de activo presente
     */
    @Query("SELECT s.activo, COUNT(s) FROM Sucursal s GROUP BY s.activo")
    List<Object[]> contarSucursalesPorEstado();

    /**
     * Listado de sucursales activas. El EntityGraph adelanta categoría y foto
     * en la misma consulta: ambas son LAZY y, sin él, cada DTO dispararía dos
     * accesos adicionales a la base.
     *
     * @return sucursales activas con esas dos relaciones inicializadas
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    List<Sucursal> findByActivoTrue();

    /**
     * Chequeo previo al alta o al cambio de dirección. La comparación ignora
     * mayúsculas para no admitir dos sucursales con la misma dirección escrita
     * de distinta forma; la unicidad estricta de la columna no cubre ese caso.
     *
     * @param direccion dirección propuesta
     * @return {@code true} si ya existe una sucursal con esa dirección
     */
    boolean existsByDireccionIgnoreCase(String direccion);

    /**
     * Chequeo previo al INSERT. Solo compiten las activas: al dar de baja se
     * libera el Place ID, que queda en null y no debe bloquear su reutilización.
     * La garantía definitiva es el índice parcial de PostgreSQL
     * {@code ux_sucursales_google_place_id}; este método solo traduce el
     * conflicto esperado en una respuesta temprana.
     *
     * @param googlePlaceId Place ID normalizado, sin espacios
     * @return {@code true} si otra sucursal activa ya lo usa
     */
    boolean existsByActivoTrueAndGooglePlaceId(String googlePlaceId);

    /**
     * Variante del chequeo anterior para el PATCH: excluye la propia sucursal
     * para que conservar su Place ID no se interprete como conflicto.
     *
     * @param googlePlaceId Place ID normalizado
     * @param id sucursal que se está modificando
     * @return {@code true} si otra sucursal activa ya lo usa
     */
    boolean existsByActivoTrueAndGooglePlaceIdAndIdNot(String googlePlaceId, Integer id);


    /**
     * Sucursales activas de una categoría cuyo nombre contiene el texto dado.
     * Se comparan nombres en minúsculas y sin espacios para que "Peluquería"
     * encuentre a "peluqueria"; {@code LOCATE > 0} equivale a un contains sin
     * depender de comodines ni de índices de trigrama.
     *
     * @param nombre texto a buscar dentro del nombre
     * @param categoria categoría que deben tener
     * @return sucursales que cumplen ambos filtros, con categoría y foto cargadas
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    @Query("""
            SELECT s FROM Sucursal s
            WHERE s.activo = true AND s.categoria.categoria = :categoria
              AND LOCATE(REPLACE(LOWER(:nombre), ' ', ''),
                         REPLACE(LOWER(s.nombre), ' ', '')) > 0
            """)
    List<Sucursal> findByNombreContainingIgnoreCaseAndCategoriaCategoriaAndActivoTrue(
            @Param("nombre") String nombre, @Param("categoria") ECategoria categoria);

    /**
     * Igual que la búsqueda por categoría y nombre, sin exigir categoría.
     *
     * @param nombre texto a buscar dentro del nombre
     * @return sucursales activas coincidentes con categoría y foto cargadas
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    @Query("""
            SELECT s FROM Sucursal s
            WHERE s.activo = true
              AND LOCATE(REPLACE(LOWER(:nombre), ' ', ''),
                         REPLACE(LOWER(s.nombre), ' ', '')) > 0
            """)
    List<Sucursal> findByNombreContainingIgnoreCaseAndActivoTrue(@Param("nombre") String nombre);

    /**
     * Sucursales activas de una categoría, sin filtro por nombre.
     *
     * @param categoria categoría a comparar con el enum persistido
     * @return sucursales de esa categoría con categoría y foto cargadas
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    List<Sucursal> findByCategoriaCategoriaAndActivoTrue(ECategoria categoria);

    /**
     * Listado global usado por el mapa y por las vistas sin paginar. Normaliza
     * los parámetros en Java antes de delegar: Hibernate no puede inferir el
     * tipo de un {@code null} pasado como argumento de {@code LOWER()} y
     * PostgreSQL lo enlaza como bytea, con el error "lower(bytea) does not
     * exist". Así la consulta recibe siempre texto no nulo y un flag que
     * habilita o deshabilita el filtro sin {@code LOWER(?)}.
     *
     * @param categoria categoría opcional; null o vacía no filtra
     * @param nombre texto opcional; se recorta y se normaliza antes de buscar
     * @return sucursales activas y operativas que cumplen los filtros
     */
    default List<Sucursal> findOperativas(ECategoria categoria, String nombre) {
        String filtro = nombre == null || nombre.isBlank() ? null : nombre.trim();
        return findOperativasFiltradas(
                categoria, filtro != null, normalizarBusqueda(filtro));
    }

    /**
     * Consulta efectiva detrás de {@link #findOperativas(ECategoria, String)}.
     * El EXISTS sobre servicios y sus empleados habilitados define la
     * disponibilidad operativa: evita un JOIN que repetiría la sucursal por
     * cada servicio/empleado y no carga esas colecciones. El filtro de nombre
     * se aplica ya normalizado y se activa solo con su flag.
     *
     * @param categoria categoría opcional; null desactiva la condición
     * @param filtrarNombre indica si debe aplicarse el filtro de nombre
     * @param nombreNormalizado nombre en minúsculas y sin espacios
     * @return sucursales activas y operativas, con categoría y foto cargadas
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    @Query("""
            SELECT s FROM Sucursal s
            WHERE s.activo = true
              AND (:categoria IS NULL OR s.categoria.categoria = :categoria)
              AND (:filtrarNombre = false
                   OR LOCATE(:nombreNormalizado,
                             REPLACE(LOWER(s.nombre), ' ', '')) > 0)
              AND EXISTS (
                  SELECT 1 FROM Servicio sv
                  JOIN sv.empleadosHabilitados eh
                  WHERE sv.sucursal = s AND sv.activo = true AND eh.activo = true
              )
            """)
    List<Sucursal> findOperativasFiltradas(
            @Param("categoria") ECategoria categoria,
            @Param("filtrarNombre") boolean filtrarNombre,
            @Param("nombreNormalizado") String nombreNormalizado);

    /**
     * Total para la paginación con los filtros de {@link #findOperativas}. A
     * diferencia de la consulta de contenido, este conteo también acepta que
     * el texto buscado sea el id de la sucursal; el listado paginado no aplica
     * esa coincidencia.
     *
     * @param categoria categoría opcional
     * @param nombre texto opcional a normalizar
     * @return cantidad de sucursales que cumple los filtros del conteo
     */
    default long contarOperativas(ECategoria categoria, String nombre) {
        String filtro = nombre == null || nombre.isBlank() ? null : nombre.trim();
        return contarOperativasFiltradas(
                categoria, filtro != null, normalizarBusqueda(filtro), filtro);
    }

    /**
     * Count que replica estado, categoría, disponibilidad y búsqueda por nombre
     * del listado, con la particularidad de admitir también id exacto mediante
     * {@code nombreOriginal}. El EXISTS evita contar dos veces una sucursal con
     * varios servicios o empleados.
     *
     * @param categoria categoría opcional
     * @param filtrarNombre habilita la condición de nombre/id
     * @param nombreNormalizado nombre en minúsculas y sin espacios
     * @param nombreOriginal texto sin normalizar, comparado con el id
     * @return total de filas que satisfacen el filtro
     */
    @Query("""
            SELECT COUNT(s) FROM Sucursal s
            WHERE s.activo = true
              AND (:categoria IS NULL OR s.categoria.categoria = :categoria)
              AND (:filtrarNombre = false
                   OR LOCATE(:nombreNormalizado,
                             REPLACE(LOWER(s.nombre), ' ', '')) > 0
                   OR STR(s.id) = :nombreOriginal)
              AND EXISTS (
                  SELECT 1 FROM Servicio sv
                  JOIN sv.empleadosHabilitados eh
                  WHERE sv.sucursal = s AND sv.activo = true AND eh.activo = true
              )
            """)
    long contarOperativasFiltradas(
            @Param("categoria") ECategoria categoria,
            @Param("filtrarNombre") boolean filtrarNombre,
            @Param("nombreNormalizado") String nombreNormalizado,
            @Param("nombreOriginal") String nombreOriginal);

    /**
     * Normaliza un texto de búsqueda a minúsculas sin espacios. Se usa
     * {@code Locale.ROOT} para que el resultado no dependa del locale del
     * servidor, y null se transforma en cadena vacía para no enlazar parámetros
     * null dentro de funciones de texto.
     *
     * @param nombre texto original o null
     * @return texto normalizado, nunca null
     */
    private static String normalizarBusqueda(String nombre) {
        return nombre == null ? "" : nombre.toLowerCase(Locale.ROOT).replace(" ", "");
    }

    /**
     * Ids paginados ordenados con la misma fórmula 50/50 del listado general.
     * La agregación de reseñas se hace en la base para no traer todas las
     * sucursales a memoria ni consultar reseñas una por una; el id desempata
     * para mantener páginas estables. Los filtros se normalizan en Java y viajan
     * con sus flags, de modo que la SQL nativa nunca recibe un null dentro de
     * LOWER o POSITION.
     *
     * @param categoria nombre del enum de categoría, o null
     * @param nombre texto libre opcional
     * @param pageable página y tamaño; la SQL solo devuelve ids en ese orden
     * @return ids de sucursales operativas en orden de ranking
     */
    default List<Integer> findIdsOperativasOrdenadasPorRanking(
            String categoria, String nombre, Pageable pageable) {
        String nombreFiltro = nombre == null || nombre.isBlank() ? null : nombre.trim();
        return findIdsOperativasOrdenadasPorRankingFiltrado(
                categoria, categoria != null,
                nombreFiltro != null, normalizarBusqueda(nombreFiltro),
                nombreFiltro, pageable);
    }

    /**
     * Ranking paginado resuelto en PostgreSQL. La CTE {@code filtradas} aplica
     * activo, categoría opcional, búsqueda por nombre o id (comparando en
     * minúsculas y sin espacios) y el EXISTS de servicios activos con empleados
     * activos. La CTE {@code puntuaciones} une reseñas, turnos y servicios para
     * agregar promedio y cantidad por sucursal; {@code maxima} guarda la mayor
     * cantidad del conjunto para normalizar la popularidad. El ORDER BY pondera
     * mitad promedio normalizado (escala 1 a 5) y mitad cantidad relativa al
     * máximo, con desempate por promedio, cantidad e id. Se usa SQL nativa por
     * los CTE y los casts numéricos; el paginador solo necesita los ids.
     *
     * @param categoria nombre del enum a comparar con la tabla de categorías
     * @param filtrarCategoria habilita la condición de categoría
     * @param filtrarNombre habilita la búsqueda por nombre o id
     * @param nombreNormalizado texto en minúsculas y sin espacios
     * @param nombreOriginal texto original, comparado con el id de la sucursal
     * @param pageable desplazamiento y límite aplicados por Spring Data
     * @return ids ordenados por ranking; la carga de entidades es otra consulta
     */
    @Query(value = """
            WITH filtradas AS (
                SELECT s.id
                FROM sucursales s
                WHERE s.activo = true
                  AND (:filtrarCategoria = false
                       OR EXISTS (
                           SELECT 1 FROM categorias c
                           WHERE c.id = s.categoria_id
                             AND c.categoria = :categoria
                       ))
                  AND (:filtrarNombre = false
                       OR POSITION(:nombreNormalizado
                                   IN REPLACE(LOWER(s.nombre), ' ', '')) > 0
                       OR CAST(s.id AS VARCHAR) = :nombreOriginal)
                  AND EXISTS (
                      SELECT 1 FROM servicios sv
                      JOIN servicio_empleados se_asig ON se_asig.servicio_id = sv.id
                      JOIN usuarios ue ON ue.id = se_asig.empleado_id
                      WHERE sv.sucursal_id = s.id AND sv.activo = true AND ue.activo = true
                  )
            ),
            puntuaciones AS (
                SELECT sv.sucursal_id AS sucursal_id,
                       COUNT(r.id) AS cantidad,
                       ROUND(CAST(AVG(r.puntuacion) AS NUMERIC), 1) AS promedio
                FROM resenias r
                JOIN turnos t ON t.id = r.turno_id
                JOIN servicios sv ON sv.id = t.servicio_id
                WHERE sv.sucursal_id IN (SELECT id FROM filtradas)
                GROUP BY sv.sucursal_id
            ),
            maxima AS (
                SELECT COALESCE(MAX(cantidad), 0) AS max_cantidad FROM puntuaciones
            )
            SELECT f.id
            FROM filtradas f
            LEFT JOIN puntuaciones p ON p.sucursal_id = f.id
            CROSS JOIN maxima m
            ORDER BY
                (0.5 * CASE WHEN COALESCE(p.cantidad, 0) > 0
                            THEN (COALESCE(p.promedio, 1) - 1) / 4.0
                            ELSE 0 END
                 + 0.5 * CASE WHEN m.max_cantidad > 0
                            THEN COALESCE(p.cantidad, 0)
                                 / CAST(m.max_cantidad AS DOUBLE PRECISION)
                            ELSE 0 END) DESC,
                CASE WHEN COALESCE(p.cantidad, 0) > 0
                     THEN COALESCE(p.promedio, 1) ELSE 0 END DESC,
                COALESCE(p.cantidad, 0) DESC,
                f.id ASC
            """, nativeQuery = true)
    List<Integer> findIdsOperativasOrdenadasPorRankingFiltrado(
            @Param("categoria") String categoria,
            @Param("filtrarCategoria") boolean filtrarCategoria,
            @Param("filtrarNombre") boolean filtrarNombre,
            @Param("nombreNormalizado") String nombreNormalizado,
            @Param("nombreOriginal") String nombreOriginal,
            Pageable pageable);

    /**
     * Búsqueda libre del listado administrativo: nombre, categoría o id. Mantiene
     * el ranking 50/50 y deja el filtro y el límite en la base.
     *
     * @param termino texto libre opcional
     * @param pageable página solicitada
     * @return ids ordenados por ranking
     */
    default List<Integer> findIdsOperativasParaAdmin(String termino, Pageable pageable) {
        return findIdsOperativasParaAdmin(termino, null, null, pageable);
    }

    /**
     * Filtros administrativos combinables: la búsqueda libre mantiene su
     * coincidencia por nombre/categoría/id y, además, nombre y categoría se
     * exigen simultáneamente. Todo se normaliza antes de pasar a la consulta.
     *
     * @param termino búsqueda libre opcional
     * @param nombre filtro estricto opcional por nombre
     * @param categoria filtro opcional por categoría
     * @param pageable página solicitada
     * @return ids ordenados por ranking
     */
    default List<Integer> findIdsOperativasParaAdmin(String termino, String nombre,
                                                     String categoria, Pageable pageable) {
        String filtroTermino = termino == null || termino.isBlank() ? null : termino.trim();
        String filtroNombre = nombre == null || nombre.isBlank() ? null : nombre.trim();
        return findIdsOperativasAdminFiltrado(
                filtroTermino != null, normalizarBusqueda(filtroTermino), filtroTermino,
                filtroNombre != null, normalizarBusqueda(filtroNombre),
                categoria, categoria != null, pageable);
    }

    /**
     * Consulta administrativa con la misma estructura de ranking que el
     * listado público. La CTE {@code filtradas} suma al filtro de nombre/id una
     * coincidencia por categoría dentro del término libre y los filtros
     * explícitos de nombre y categoría; la disponibilidad se comprueba con el
     * EXISTS de servicios y empleados activos. Después se agrega el promedio y
     * la cantidad de reseñas por sucursal y se ordena con la fórmula 50/50,
     * normalizando la popularidad contra la mayor cantidad del conjunto.
     *
     * @param filtrarTermino habilita la búsqueda libre por nombre/categoría/id
     * @param terminoNormalizado término en minúsculas y sin espacios
     * @param terminoOriginal término sin normalizar, comparado con el id
     * @param filtrarNombre habilita el filtro estricto por nombre
     * @param nombreNormalizado nombre en minúsculas y sin espacios
     * @param categoria nombre del enum para el filtro estricto
     * @param filtrarCategoria habilita el filtro estricto por categoría
     * @param pageable desplazamiento y límite aplicados por Spring Data
     * @return ids ordenados por ranking administrativo
     */
    @Query(value = """
            WITH filtradas AS (
                SELECT s.id
                FROM sucursales s
                WHERE s.activo = true
                  AND (:filtrarTermino = false
                       OR POSITION(:terminoNormalizado
                                   IN REPLACE(LOWER(s.nombre), ' ', '')) > 0
                       OR CAST(s.id AS VARCHAR) = :terminoOriginal
                       OR EXISTS (
                           SELECT 1 FROM categorias c
                           WHERE c.id = s.categoria_id
                             AND POSITION(:terminoNormalizado
                                          IN LOWER(CAST(c.categoria AS VARCHAR))) > 0
                       ))
                  AND (:filtrarNombre = false
                       OR POSITION(:nombreNormalizado
                                   IN REPLACE(LOWER(s.nombre), ' ', '')) > 0)
                  AND (:filtrarCategoria = false
                       OR EXISTS (
                           SELECT 1 FROM categorias c
                           WHERE c.id = s.categoria_id
                             AND c.categoria = :categoria
                       ))
                  AND EXISTS (
                      SELECT 1 FROM servicios sv
                      JOIN servicio_empleados se_asig ON se_asig.servicio_id = sv.id
                      JOIN usuarios ue ON ue.id = se_asig.empleado_id
                      WHERE sv.sucursal_id = s.id AND sv.activo = true AND ue.activo = true
                  )
            ),
            puntuaciones AS (
                SELECT sv.sucursal_id AS sucursal_id,
                       COUNT(r.id) AS cantidad,
                       ROUND(CAST(AVG(r.puntuacion) AS NUMERIC), 1) AS promedio
                FROM resenias r
                JOIN turnos t ON t.id = r.turno_id
                JOIN servicios sv ON sv.id = t.servicio_id
                WHERE sv.sucursal_id IN (SELECT id FROM filtradas)
                GROUP BY sv.sucursal_id
            ),
            maxima AS (
                SELECT COALESCE(MAX(cantidad), 0) AS max_cantidad FROM puntuaciones
            )
            SELECT f.id
            FROM filtradas f
            LEFT JOIN puntuaciones p ON p.sucursal_id = f.id
            CROSS JOIN maxima m
            ORDER BY
                (0.5 * CASE WHEN COALESCE(p.cantidad, 0) > 0
                            THEN (COALESCE(p.promedio, 1) - 1) / 4.0
                            ELSE 0 END
                 + 0.5 * CASE WHEN m.max_cantidad > 0
                            THEN COALESCE(p.cantidad, 0)
                                 / CAST(m.max_cantidad AS DOUBLE PRECISION)
                            ELSE 0 END) DESC,
                CASE WHEN COALESCE(p.cantidad, 0) > 0
                     THEN COALESCE(p.promedio, 1) ELSE 0 END DESC,
                COALESCE(p.cantidad, 0) DESC,
                f.id ASC
            """, nativeQuery = true)
    List<Integer> findIdsOperativasAdminFiltrado(
            @Param("filtrarTermino") boolean filtrarTermino,
            @Param("terminoNormalizado") String terminoNormalizado,
            @Param("terminoOriginal") String terminoOriginal,
            @Param("filtrarNombre") boolean filtrarNombre,
            @Param("nombreNormalizado") String nombreNormalizado,
            @Param("categoria") String categoria,
            @Param("filtrarCategoria") boolean filtrarCategoria,
            Pageable pageable);

    /**
     * Total del listado administrativo solo con búsqueda libre.
     *
     * @param termino texto libre opcional
     * @return cantidad de sucursales operativas que coinciden
     */
    default long contarOperativasParaAdmin(String termino) {
        return contarOperativasParaAdmin(termino, null, null);
    }

    /**
     * Normaliza el término y el nombre antes de contar, igual que la consulta
     * de contenido, para que ambos usen la misma comparación sin espacios.
     *
     * @param termino búsqueda libre opcional
     * @param nombre filtro estricto opcional por nombre
     * @param categoria filtro opcional por categoría
     * @return cantidad de sucursales operativas que cumplen los filtros
     */
    default long contarOperativasParaAdmin(String termino, String nombre, ECategoria categoria) {
        String filtroTermino = termino == null || termino.isBlank() ? null : termino.trim();
        String filtroNombre = nombre == null || nombre.isBlank() ? null : nombre.trim();
        return contarOperativasAdminFiltrado(
                filtroTermino != null, normalizarBusqueda(filtroTermino), filtroTermino,
                filtroNombre != null, normalizarBusqueda(filtroNombre),
                categoria);
    }

    /**
     * Conteo que replica los filtros administrativos: término libre por
     * nombre, id o categoría, filtros estrictos de nombre y categoría y la
     * condición de operatividad. El EXISTS evita duplicar filas por servicios
     * o empleados y mantiene correspondencia con la consulta paginada.
     *
     * @param filtrarTermino habilita la búsqueda libre
     * @param terminoNormalizado término en minúsculas y sin espacios
     * @param terminoOriginal término sin normalizar, comparado con el id
     * @param filtrarNombre habilita el filtro estricto por nombre
     * @param nombreNormalizado nombre en minúsculas y sin espacios
     * @param categoria categoría opcional
     * @return total de sucursales que cumplen los filtros
     */
    @Query("""
            SELECT COUNT(s) FROM Sucursal s
            WHERE s.activo = true
              AND (:filtrarTermino = false
                   OR LOCATE(:terminoNormalizado,
                             REPLACE(LOWER(s.nombre), ' ', '')) > 0
                   OR STR(s.id) = :terminoOriginal
                   OR LOCATE(:terminoNormalizado,
                             LOWER(CAST(s.categoria.categoria AS string))) > 0)
              AND (:filtrarNombre = false
                   OR LOCATE(:nombreNormalizado,
                             REPLACE(LOWER(s.nombre), ' ', '')) > 0)
              AND (:categoria IS NULL OR s.categoria.categoria = :categoria)
              AND EXISTS (
                  SELECT 1 FROM Servicio sv
                  JOIN sv.empleadosHabilitados eh
                  WHERE sv.sucursal = s AND sv.activo = true AND eh.activo = true
              )
            """)
    long contarOperativasAdminFiltrado(
            @Param("filtrarTermino") boolean filtrarTermino,
            @Param("terminoNormalizado") String terminoNormalizado,
            @Param("terminoOriginal") String terminoOriginal,
            @Param("filtrarNombre") boolean filtrarNombre,
            @Param("nombreNormalizado") String nombreNormalizado,
            @Param("categoria") ECategoria categoria);

    /**
     * Carga en una sola consulta las entidades de una página ya ordenada por la
     * SQL de ranking. El EntityGraph adelanta categoría y foto, necesarias para
     * SucursalMiniDTO; el orden no se rehace acá sino en el servicio, a partir
     * de la lista de ids recibida.
     *
     * @param ids ids devueltos por la consulta paginada
     * @return sucursales correspondientes a esos ids
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    @Query("SELECT s FROM Sucursal s WHERE s.id IN :ids")
    List<Sucursal> findByIdsConCategoriaYFoto(@Param("ids") List<Integer> ids);

    /**
     * Sección "nuevas": sucursales activas dadas de alta desde una fecha, que
     * además puedan recibir turnos. El desempate por id hace estable la pagina
     * cuando dos sucursales comparten fecha de creación.
     *
     * @param desde fecha mínima inclusiva de creación
     * @param pageable límite de la sección
     * @return sucursales nuevas y operativas, más recientes primero
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    @Query("""
            SELECT s FROM Sucursal s
            WHERE s.activo = true
              AND s.fechaCreacion >= :desde
              AND EXISTS (
                  SELECT 1 FROM Servicio sv
                  JOIN sv.empleadosHabilitados eh
                  WHERE sv.sucursal = s AND sv.activo = true AND eh.activo = true
              )
            ORDER BY s.fechaCreacion DESC, s.id DESC
            """)
    List<Sucursal> findOperativasNuevas(@Param("desde") LocalDate desde,
                                        Pageable pageable);

    /**
     * Sucursales activas donde el usuario figura como empleador o como empleado;
     * la condición sobre la colección se resuelve en la base y el EntityGraph
     * carga categoría y foto para el listado de "mis sucursales".
     *
     * @param email email del principal autenticado
     * @return sucursales activas vinculadas al usuario por cualquiera de los dos roles
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    @Query("""
                SELECT s FROM Sucursal s
                WHERE s.activo = true
                AND (
                    s.empleador.email = :email
                    OR :email IN (
                        SELECT e.email FROM s.empleados e
                    )
                )
            """)
    List<Sucursal> findSucursalesDondeEsta(String email);

    /**
     * Sucursales activas donde el usuario es empleado, excluyendo aquellas que
     * solo administra. El EXISTS evita traer la colección completa de empleados.
     *
     * @param email email del empleado
     * @return sucursales en las que está dado de alta como empleado
     */
    @EntityGraph(attributePaths = {"categoria", "fotoPerfil"})
    @Query("""
                SELECT s FROM Sucursal s
                WHERE s.activo = true
                AND EXISTS (
                    SELECT 1 FROM s.empleados e WHERE e.email = :email
                )
            """)
    List<Sucursal> findSucursalesDondeEsEmpleado(@Param("email") String email);

    /**
     * Ids de todas las sucursales vinculadas al usuario, incluidas las
     * inactivas: el historial de pagos debe seguir consultable aunque la
     * sucursal se haya dado de baja. PagoApiService la usa para no cargar
     * sucursales completas y comprobar pertenencia una por una.
     *
     * @param email email del usuario
     * @return ids de sus sucursales como empleador o empleado
     */
    @Query("""
                SELECT s.id FROM Sucursal s
                WHERE s.empleador.email = :email
                    OR EXISTS (
                        SELECT 1 FROM s.empleados e WHERE e.email = :email
                    )
            """)
    List<Integer> findIdsSucursalesDelUsuario(@Param("email") String email);

    /**
     * Variante para validaciones de permisos: trae el empleador en la misma
     * consulta, de modo que comparar su email no dispare un lazy load.
     *
     * @param id id de la sucursal activa
     * @return la sucursal con su empleador inicializado, o vacío si no existe
     */
    @EntityGraph(attributePaths = {"empleador"})
    @Query("SELECT s FROM Sucursal s WHERE s.id = :id AND s.activo = true")
    Optional<Sucursal> findByIdConEmpleador(@Param("id") Integer id);

    /**
     * Consulta de detalle: categoría, foto, empleador y empleados se cargan en
     * una sola sentencia para que el mapeo a SucursalResponseDTO no provoque
     * consultas lazy por cada relación.
     *
     * @param id id de la sucursal activa
     * @return sucursal con el detalle completo, o vacío si no existe
     */
    @EntityGraph(attributePaths = {
            "categoria", "fotoPerfil", "empleador", "empleados"})
    @Query("SELECT s FROM Sucursal s WHERE s.id = :id AND s.activo = true")
    Optional<Sucursal> findByIdConDetalle(@Param("id") Integer id);

    /**
     * Verificación de pertenencia resuelta en la base: empleador o empleado,
     * sin importar el estado de la relación. El llamador interpreta el total
     * como booleano, evitando cargar la colección de empleados.
     *
     * @param sucursalId sucursal a consultar
     * @param email email del usuario
     * @return cuántas sucursales con ese id cumplieron la condición (0 o 1)
     */
    @Query("""
                SELECT COUNT(s) FROM Sucursal s
                WHERE s.id = :sucursalId
                    AND (
                        s.empleador.email = :email
                        OR EXISTS (
                            SELECT 1 FROM s.empleados e WHERE e.email = :email
                        )
                    )
            """)
    long contarUsuarioEnSucursal(
            @Param("sucursalId") Integer sucursalId,
            @Param("email") String email);

    /**
     * Pertenencia actual del empleado asignado a un turno: consulta la relación
     * vigente en sucursal_empleados sin filtrar por activo. La baja lógica
     * conserva la fila, y el detalle del turno debe poder distinguir ese
     * escenario de una desvinculación efectiva.
     *
     * @param sucursalId sucursal del turno
     * @param empleadoId empleado asignado
     * @return {@code true} si la asignación sigue presente
     */
    @Query("""
                SELECT CASE WHEN COUNT(e) > 0 THEN true ELSE false END
                FROM Sucursal s JOIN s.empleados e
                WHERE s.id = :sucursalId AND e.id = :empleadoId
            """)
    boolean existeEmpleadoEnSucursal(
            @Param("sucursalId") Integer sucursalId,
            @Param("empleadoId") Integer empleadoId);


}

