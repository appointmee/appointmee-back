package com.gg.turnlook.features.sucursal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Acceso al historial de visitas. Cada fila es única por usuario y sucursal,
 * por lo que el repositorio sirve tanto para localizar el registro a refrescar
 * como para listar las sucursales vistas por un usuario.
 */
public interface SucursalVisitaRepository extends JpaRepository<SucursalVisita, Integer> {

    /**
     * Busca el registro a actualizar al registrar una visita repetida.
     *
     * @param usuarioId usuario que visitó
     * @param sucursalId sucursal visitada
     * @return visita existente, o vacío si es la primera
     */
    Optional<SucursalVisita> findByUsuarioIdAndSucursalId(Integer usuarioId, Integer sucursalId);

    /**
     * Sucursales vistas por el usuario que siguen activas y pueden recibir
     * turnos: el EXISTS verifica servicios activos con empleados habilitados
     * sin multiplicar filas. La restricción única evita repetidos; se ordena
     * por fecha de visita descendente y se desempata por id. El EntityGraph
     * trae sucursal, categoría y foto para armar el DTO sin lazy loads.
     *
     * @param usuarioId usuario cuyo historial se consulta
     * @param pageable límite de la sección
     * @return sucursales operativas vistas recientemente
     */
    @EntityGraph(attributePaths = {"sucursal", "sucursal.categoria", "sucursal.fotoPerfil"})
    @Query("""
            SELECT v.sucursal FROM SucursalVisita v
            WHERE v.usuario.id = :usuarioId
              AND v.sucursal.activo = true
              AND EXISTS (
                  SELECT 1 FROM Servicio sv
                  JOIN sv.empleadosHabilitados eh
                  WHERE sv.sucursal = v.sucursal AND sv.activo = true AND eh.activo = true
              )
            ORDER BY v.fechaVisita DESC, v.sucursal.id ASC
            """)
    List<Sucursal> findSucursalesRecientesOperativas(
            @Param("usuarioId") Integer usuarioId, Pageable pageable);

}
