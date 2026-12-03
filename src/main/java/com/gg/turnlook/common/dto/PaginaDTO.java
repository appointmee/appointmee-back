package com.gg.turnlook.common.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Contrato común de paginación para respuestas de listados.
 * Expone el contenido y los metadatos necesarios para que el cliente navegue páginas.
 *
 * @param <T> tipo de elemento contenido en la página
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaginaDTO<T> {

    private List<T> content;
    private long totalElements;
    private int totalPages;
    private int number;
    private int size;

}
