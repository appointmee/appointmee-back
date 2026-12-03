package com.gg.turnlook.features.usuario.dto;

import com.gg.turnlook.features.sucursal.dto.SucursalMiniDTO;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;







/**
 * Perfil consultable por el propio usuario o por un administrador. Las
 * sucursales son solo las activas donde trabaja y ya incluyen puntuación,
 * categoría y foto resuelta.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UsuarioPerfilResponseDTO {


    private Integer id;
    private String nombre;
    private String apellido;
    private String email;
    private LocalDate fechaCreacion;
    /** URL de Cloudinary o imagen predeterminada cuando no hay foto. */
    private String fotoPerfil;
    /** Nombres de ERol asignados al usuario. */
    private Set<String> roles;
    private List<SucursalMiniDTO> sucursalesEmpleado;

}


