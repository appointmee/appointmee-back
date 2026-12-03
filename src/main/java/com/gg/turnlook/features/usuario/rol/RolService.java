package com.gg.turnlook.features.usuario.rol;

import com.gg.turnlook.common.exception.NotFoundException;
import org.springframework.stereotype.Service;





/** Resuelve los roles del catálogo usados al crear usuarios. */
@Service
public class RolService {


    private final RolRepository rolRepo;


    public RolService(RolRepository rolRepo) {
        this.rolRepo = rolRepo;
    }



    /**
     * Obtiene un rol del catálogo para asignarlo a un usuario.
     *
     * @param rol rol buscado
     * @return la entidad Rol persistida
     * @throws NotFoundException si el rol no existe en la base
     */
    public Rol listarPorRol(ERol rol){
        return rolRepo.findByRol(rol)
                .orElseThrow(() -> new NotFoundException("No se encontró el rol ingresado"));
    }
}
