package com.gg.turnlook.features.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Solicitud de envío de un mensaje. El UUID del cliente es la clave de idempotencia:
 * reintentar con el mismo valor en una conversación no duplica el mensaje.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class MensajeCrearDTO {

    /** Texto del mensaje; el servicio lo recorta antes de validar longitud. */
    @NotBlank(message = "El mensaje no puede estar vacío")
    @Size(max = 2000, message = "El mensaje no puede superar los 2000 caracteres")
    private String contenido;

    /** UUID generado por el cliente para identificar el envío ante reintentos. */
    @NotNull(message = "Falta el identificador del mensaje")
    private UUID clienteMensajeId;
}
