package com.gg.turnlook.features.sucursal.categoria;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso al catálogo de rubros. No necesita consultas propias: el alta de
 * sucursal solo resuelve un id con {@code findById} y los formularios listan
 * todas las filas con {@code findAll}.
 */
public interface CategoriaRepository extends JpaRepository<Categoria, Integer> {

}
