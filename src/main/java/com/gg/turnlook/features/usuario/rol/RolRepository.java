package com.gg.turnlook.features.usuario.rol;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;



/** Acceso al catálogo de roles persistidos. */
public interface RolRepository extends JpaRepository<Rol,Integer> {

    /** @return el rol con ese nombre, vacío si el catálogo no lo tiene cargado. */
    Optional<Rol> findByRol(ERol rol);
}
