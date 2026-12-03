package com.gg.turnlook.features.usuario.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;






/** Fila del listado administrativo: proyección mínima de un usuario. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UsuarioMiniAdminDTO {


    private Integer id;
    private String nombre;
    private String apellido;
    /** Copia del campo activo: false indica una cuenta dada de baja. */
    private boolean estado;
    /** URL de la foto o imagen predeterminada cuando no tiene. */
    private String fotoPerfil;

}

