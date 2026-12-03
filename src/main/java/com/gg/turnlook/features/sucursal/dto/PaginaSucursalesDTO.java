package com.gg.turnlook.features.sucursal.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Página del listado general o administrativo con los metadatos de Spring Data.
 * {@code number} empieza en 0 y {@code size} es el tamaño efectivo de la página
 * que fija el servicio, no necesariamente el parámetro enviado por el cliente.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaginaSucursalesDTO {

    /** Sucursales de la página, en el orden devuelto por la SQL de ranking. */
    private List<SucursalMiniDTO> content;
    /** Total de sucursales que cumplen los filtros, en todas las páginas. */
    private long totalElements;
    /** Cantidad de páginas que Spring Data calcula con el total y el tamaño. */
    private int totalPages;
    /** Índice de esta página, comenzando en 0. */
    private int number;
    /** Tamaño real de la página. */
    private int size;

}
