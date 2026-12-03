package com.gg.turnlook.features.imagen.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;




/** Identificación y URL de una imagen asociada a una sucursal. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ImagenResponseDTO {


    private Integer id;
    private String url;

}


