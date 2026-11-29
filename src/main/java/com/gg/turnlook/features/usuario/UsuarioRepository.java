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




public interface UsuarioRepository extends JpaRepository<Usuario,Integer> {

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

    @Query("""
            SELECT r.rol, COUNT(DISTINCT u.id)
            FROM Usuario u JOIN u.roles r
            WHERE u.activo = true AND r.rol IN :roles
            GROUP BY r.rol
            """)
    List<Object[]> contarUsuariosActivosPorRol(@Param("roles") List<ERol> roles);


    // fotoPerfil se trae junto con los roles porque el perfil y varias
    // respuestas de usuario necesitan la foto sin disparar una query extra.
    @EntityGraph(attributePaths = {"roles", "fotoPerfil"})
    Optional<Usuario> findByEmailAndActivoTrue(String email);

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

    @Query("select u.id from Usuario u where u.email = :email and u.activo = true")
    Optional<Integer> findIdByEmailAndActivoTrue(@Param("email") String email);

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

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"roles", "fotoPerfil"})
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> bloquearPorId(Integer id);

    boolean existsByEmail(String email);

    Optional<Usuario> findByEmailAndActivoFalse(String email);

    boolean existsByEmailAndActivoFalse(String email);


    // Listado administrativo: los filtros se resuelven en la base y solo se
    // proyectan los campos necesarios para mapear UsuarioMiniAdminDTO. Nombre,
    // apellido y email admiten coincidencia parcial sin distinguir mayúsculas;
    // el rol se comprueba con EXISTS para no duplicar filas de usuarios con
    // varios roles.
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

    /** Variante paginada: cuenta con los mismos filtros que la consulta. */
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
