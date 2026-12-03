package com.gg.turnlook.common.util;

import com.gg.turnlook.common.exception.BadRequestException;

/**
 * Utilidad de paginación compartida para listados.
 * Centraliza el tamaño de página y la validación del parámetro {@code page}.
 */
public final class PaginacionUtil {

    /** Tamaño de página fijo usado por los listados paginados. */
    public static final int TAMANO_PAGINA = 10;

    private PaginacionUtil() {
    }

    /**
     * Convierte el parámetro de página a entero validado.
     * Acepta {@code null} o vacío como página 0; rechaza negativos y valores no numéricos.
     *
     * @param valor valor recibido como texto
     * @return número de página base cero
     * @throws BadRequestException si el valor es negativo o no es un entero
     */
    public static int pagina(String valor) {
        if (valor == null || valor.isBlank()) {
            return 0;
        }
        try {
            int numero = Integer.parseInt(valor.trim());
            if (numero < 0) {
                throw new BadRequestException("El parÃ¡metro page no puede ser negativo");
            }
            return numero;
        } catch (NumberFormatException e) {
            throw new BadRequestException(
                    "El parÃ¡metro page debe ser un nÃºmero entero");
        }
    }

}
