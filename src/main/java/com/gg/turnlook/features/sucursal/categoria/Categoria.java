package com.gg.turnlook.features.sucursal.categoria;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Rubro disponible para una sucursal. La tabla funciona como catálogo: guarda
 * el id que envía el cliente y el nombre del enum como texto legible, de modo
 * que agregar un rubro no exige cambiar el código.
 */
@Entity
@Table(name = "categorias")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Categoria {

    /** Identificador generado por la base, usado en el alta y el PATCH de sucursal. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Rubro persistido como cadena; la API lo expone también como {@link ECategoria}. */
    @Enumerated(EnumType.STRING)
    private ECategoria categoria;

    /**
     * Crea una categoría a partir del enum, sin id: la base lo asigna al insertar.
     *
     * @param categoria rubro a persistir
     */
    public Categoria(ECategoria categoria) {
        this.categoria = categoria;
    }

}
