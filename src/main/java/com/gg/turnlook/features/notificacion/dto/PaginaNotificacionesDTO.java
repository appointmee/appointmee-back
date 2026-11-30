package com.gg.turnlook.features.notificacion.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Página de notificaciones con el contador de no leídas ya calculado. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaginaNotificacionesDTO {

    /** Notificaciones de la página, ordenadas de más recientes a más antiguas. */
    private List<NotificacionDTO> contenido;
    /** Índice de página devuelto, empezando en cero. */
    private int pagina;
    /** Tamaño efectivo de la página, ya normalizado por el servicio. */
    private int tamano;
    /** Total de notificaciones que pasan los filtros. */
    private long totalElementos;
    /** Cantidad de páginas disponibles con ese filtro. */
    private int totalPaginas;
    /** No leídas del usuario, calculadas aparte para no depender de la página actual. */
    private long noLeidas;
}
