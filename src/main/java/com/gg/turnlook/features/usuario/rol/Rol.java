package com.gg.turnlook.features.usuario.rol;

import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.minidev.json.annotate.JsonIgnore;



/** Rol del catálogo, compartido por varios usuarios a través de usuario_roles. */
@Entity
@Table(name = "roles")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Rol {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Nombre del perfil, almacenado como texto para que el catálogo sea legible. */
    @Enumerated(EnumType.STRING)
    private ERol rol;

    /** Lado inverso de la relación; no se serializa para evitar ciclos. */
    @ManyToMany(mappedBy = "roles")
    @JsonIgnore
    private Set<Usuario> usuarios = new HashSet<>();

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Rol)) return false;
        Rol rol = (Rol) o;
        return id != null && id.equals(rol.id);
    }



    /** @return el nombre del rol en formato {@link ERol}. */
    public String getNombre(){
        return rol.name();
    }


    /** Hash constante: dos roles sin id son distintos y dos con el mismo id son iguales. */
    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
