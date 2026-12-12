package com.gg.turnlook.features.usuario;

import com.gg.turnlook.features.usuario.dto.UsuarioMiniAdminDTO;
import com.gg.turnlook.features.usuario.rol.ERol;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;




/** Consultas de usuarios y proyecciones para los listados y estadísticas. */
public interface UsuarioRepository extends JpaRepository<Usuario,Integer> {

    /**
     * Altas por fecha y rol para el gráfico administrativo. El join trae un par
     * [fechaCreacion, rol] por cada rol del usuario, dentro del rango inclusivo.
     *
     * @param desde fecha inicial del rango
     * @param hasta fecha final del rango
     * @param roles roles que se incluyen en el gráfico
     * @return filas [LocalDate, ERol] ordenadas por fecha
     */
    @Query("""
            SELECT u.fechaCreacion, r.rol
            FROM Usuario u JOIN u.roles r
            WHERE u.fechaCreacion >= :desde AND u.fechaCreacion <= :hasta
              AND r.rol IN :roles
            ORDER BY u.fechaCreacion
            """)
    List<Object[]> findAltasPorFechaYRol(@Param("desde") LocalDate desde,
                                         @Param("hasta") LocalDate hasta,
                                         @Param("roles") List<ERol> roles);

    /**
     * Cuenta usuarios activos por rol para el gráfico administrativo. El
     * COUNT(DISTINCT u.id) evita duplicar a quienes tienen varios roles y el
     * GROUP BY produce una fila por rol.
     *
     * @param roles roles que se incluyen en el conteo
     * @return filas [ERol, cantidad]
     */
    @Query("""
            SELECT r.rol, COUNT(DISTINCT u.id)
            FROM Usuario u JOIN u.roles r
            WHERE u.activo = true AND r.rol IN :roles
            GROUP BY r.rol
            """)
    List<Object[]> contarUsuariosActivosPorRol(@Param("roles") List<ERol> roles);


    /**
     * Busca una cuenta activa por email. El EntityGraph trae roles y foto en la
     * misma consulta, necesarios para la sesión y las respuestas de usuario.
     *
     * @param email correo normalizado
     * @return el usuario activo, si existe
     */
    @EntityGraph(attributePaths = {"roles", "fotoPerfil"})
    Optional<Usuario> findByEmailAndActivoTrue(String email);

    @Query("select distinct u from Usuario u join u.roles r where u.activo = true and r.rol = :rol")
    List<Usuario> findActivosPorRol(@Param("rol") ERol rol);

    /**
     * Carga un usuario con sus roles, sin foto ni sucursales.
     *
     * @param id identificador del usuario
     * @return el usuario con los roles inicializados
     */
    @EntityGraph(attributePaths = {"roles"})
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> findByIdConRoles(@Param("id") Integer id);

    // Perfil completo: roles, foto y sucursales con su categoria y foto.
    @EntityGraph(attributePaths = {
            "roles", "fotoPerfil",
            "sucursalesEmpleado", "sucursalesEmpleado.categoria",
            "sucursalesEmpleado.fotoPerfil"})
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> findByIdConPerfil(@Param("id") Integer id);

    /**
     * Proyección de solo el id para el login: evita cargar la entidad completa
     * antes de aplicar el bloqueo pesimista y autenticar la contraseña.
     *
     * @param email correo normalizado
     * @return id del usuario activo, si existe
     */
    @Query("select u.id from Usuario u where u.email = :email and u.activo = true")
    Optional<Integer> findIdByEmailAndActivoTrue(@Param("email") String email);

    /**
     * Empleados activos de una sucursal activa. El join parte de Sucursal, el
     * DISTINCT evita repetir por relaciones y el orden es por apellido, nombre
     * e id para que la lista sea estable.
     *
     * @param sucursalId sucursal buscada
     * @return empleados con la foto cargada
     */
    @EntityGraph(attributePaths = {"fotoPerfil"})
    @Query("""
            SELECT DISTINCT u
            FROM Sucursal s
            JOIN s.empleados u
            WHERE s.id = :sucursalId
                AND s.activo = true
                AND u.activo = true
            ORDER BY u.apellido ASC, u.nombre ASC, u.id ASC
            """)
    List<Usuario> findActivosBySucursalId(@Param("sucursalId") Integer sucursalId);

    /**
     * Carga el usuario con roles y foto bajo bloqueo pesimista: serialize los
     * cambios concurrentes de credenciales, estado y verificación.
     *
     * @param id identificador del usuario
     * @return el usuario bloqueado, si existe
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"roles", "fotoPerfil"})
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> bloquearPorId(Integer id);

    /** @return true si algún usuario, activo o no, usa ese correo. */
    boolean existsByEmail(String email);

    /** @return la cuenta dada de baja con ese correo, usada al intentar recuperarla. */
    Optional<Usuario> findByEmailAndActivoFalse(String email);

    /** @return true si existe una cuenta dada de baja con ese correo. */
    boolean existsByEmailAndActivoFalse(String email);


    /**
     * Listado administrativo: los filtros se resuelven en la base y solo se
     * proyectan los campos necesarios para mapear UsuarioMiniAdminDTO. Nombre,
     * apellido y email admiten coincidencia parcial sin distinguir mayúsculas;
     * el rol se comprueba con EXISTS para no duplicar filas de usuarios con
     * varios roles. El LEFT JOIN incluye a quienes no tienen foto.
     *
     * @param nombre filtro parcial opcional
     * @param apellido filtro parcial opcional
     * @param activo filtro de estado opcional
     * @param email filtro parcial opcional
     * @param filtrarRol indica si se aplica el filtro de rol
     * @param rol rol buscado cuando filtrarRol es true
     * @param pageable página solicitada
     * @return filas [id, nombre, apellido, activo, urlFoto]
     */
    @Query("""
                SELECT u.id, u.nombre, u.apellido, u.activo, foto.url
                FROM Usuario u
                LEFT JOIN u.fotoPerfil foto
                WHERE (CAST(:nombre AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:nombre AS string)), LOWER(u.nombre)) > 0)
                    AND (CAST(:apellido AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:apellido AS string)), LOWER(u.apellido)) > 0)
                    AND (CAST(:email AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:email AS string)), LOWER(u.email)) > 0)
                    AND (CAST(:activo AS boolean) IS NULL OR u.activo = :activo)
                    AND (:filtrarRol = false
                        OR EXISTS (SELECT 1 FROM u.roles r WHERE r.rol = :rol))
                ORDER BY u.id
            """)
    List<Object[]> buscarMiniAdmin(
            @Param("nombre") String nombre,
            @Param("apellido") String apellido,
            @Param("activo") Boolean activo,
            @Param("email") String email,
            @Param("filtrarRol") boolean filtrarRol,
            @Param("rol") ERol rol,
            Pageable pageable);

    /**
     * Variante paginada con los mismos filtros y proyección. La countQuery
     * omite el join con fotoPerfil porque el conteo no la necesita y así no se
     * duplican filas; los parámetros nulos se neutralizan con CAST para que la
     * condición no descarte registros.
     *
     * @return página de filas [id, nombre, apellido, activo, urlFoto]
     */
    @Query(value = """
                SELECT u.id, u.nombre, u.apellido, u.activo, foto.url
                FROM Usuario u
                LEFT JOIN u.fotoPerfil foto
                WHERE (CAST(:nombre AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:nombre AS string)), LOWER(u.nombre)) > 0)
                    AND (CAST(:apellido AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:apellido AS string)), LOWER(u.apellido)) > 0)
                    AND (CAST(:email AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:email AS string)), LOWER(u.email)) > 0)
                    AND (CAST(:activo AS boolean) IS NULL OR u.activo = :activo)
                    AND (:filtrarRol = false
                        OR EXISTS (SELECT 1 FROM u.roles r WHERE r.rol = :rol))
                ORDER BY u.id
            """,
            countQuery = """
                SELECT COUNT(u) FROM Usuario u
                WHERE (CAST(:nombre AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:nombre AS string)), LOWER(u.nombre)) > 0)
                    AND (CAST(:apellido AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:apellido AS string)), LOWER(u.apellido)) > 0)
                    AND (CAST(:email AS string) IS NULL
                        OR LOCATE(LOWER(CAST(:email AS string)), LOWER(u.email)) > 0)
                    AND (CAST(:activo AS boolean) IS NULL OR u.activo = :activo)
                    AND (:filtrarRol = false
                        OR EXISTS (SELECT 1 FROM u.roles r WHERE r.rol = :rol))
            """)
    Page<Object[]> buscarMiniAdminPagina(
            @Param("nombre") String nombre,
            @Param("apellido") String apellido,
            @Param("activo") Boolean activo,
            @Param("email") String email,
            @Param("filtrarRol") boolean filtrarRol,
            @Param("rol") ERol rol,
            Pageable pageable);

}
