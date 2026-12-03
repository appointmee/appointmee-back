package com.gg.turnlook.features.chat.dto;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Resumen para la bandeja de conversaciones: estado, último mensaje y no leídos. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ConversacionResumenDTO {

    private Integer id;
    private Integer sucursalId;
    private String sucursalNombre;
    private Integer turnoId;
    /** Nombre del servicio del turno asociado, si lo hay. */
    private String servicioNombre;
    /** Cliente que solicitó el turno (participante del chat). */
    private String clienteNombre;
    /** Empleado asignado al turno; es quien atiende y participa del chat. */
    private String profesionalNombre;
    private LocalDateTime fechaCreacion;
    /** Vista previa del contenido del último mensaje, o nulo si aún no hay mensajes. */
    private String ultimoMensaje;
    /** Fecha del último mensaje; criterio de orden del listado, con nulos al final. */
    private LocalDateTime ultimoMensajeFecha;
    /** Mensajes ajenos posteriores a la marca de lectura de este usuario. */
    private long noLeidos;
    /** Nombre del otro participante, calculado excluyendo al usuario autenticado. */
    private String interlocutor;
    /** Rol del usuario autenticado en el chat, derivado del turno. */
    private String rol;
}
