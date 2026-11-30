package com.gg.turnlook.features.sucursal.categoria;

/**
 * Rubros que puede tener una sucursal. El nombre se persiste como texto en
 * {@link Categoria#getCategoria()} y se usa en los filtros por categoría; el
 * controlador acepta estos valores directamente desde la query.
 */
public enum ECategoria {

    PELUQUERIA,
    SPA,
    VETERINARIA,
    ODONTOLOGIA,
    PODOLOGIA,
    TATUAJE,
    MANICURA,
    BARBERIA,
    PELUQUERIA_CANINA,
    FOTOGRAFIA,
    OCULISTA,
    MASAJE,
    DEPILACION


}
