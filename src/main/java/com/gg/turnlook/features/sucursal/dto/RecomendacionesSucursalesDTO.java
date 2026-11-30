package com.gg.turnlook.features.sucursal.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Secciones horizontales del Home. Las listas personales llegan vacías cuando
 * no hay usuario autenticado o no hay datos suficientes para armarlas.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecomendacionesSucursalesDTO {

    /** Top del ranking general 50/50. */
    private List<SucursalMiniDTO> mejores;
    /** Sucursales con más turnos confirmados o realizados en los últimos 30 días. */
    private List<SucursalMiniDTO> masDemandadas;
    /** Altas recientes que ya pueden recibir turnos. */
    private List<SucursalMiniDTO> nuevas;
    /** Últimas sucursales visitadas por el usuario, solo si está autenticado. */
    private List<SucursalMiniDTO> vistasRecientes;
    /** Sugerencias por categorías preferidas, sin sucursales ya reservadas. */
    private List<SucursalMiniDTO> paraVos;
    /** Adelanto del listado general para el acceso a la página completa. */
    private List<SucursalMiniDTO> todas;

}
