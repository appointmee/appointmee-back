package com.gg.turnlook.common.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Contenedor de vista previa para listados con carga progresiva.
 * Incluye los primeros registros y un indicador de si existen más elementos.
 *
 * @param <T> tipo de elemento contenido en la vista previa
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class VistaPreviaDTO<T> {

    private List<T> content;
    private long totalElements;
    private boolean hayMas;

}
