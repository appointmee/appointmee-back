package com.gg.turnlook.features.imagen;

import com.gg.turnlook.features.sucursal.Sucursal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;







/** Consultas de imágenes y comprobación de uso de los recursos de Cloudinary. */
public interface ImagenRepository extends JpaRepository<Imagen, Integer> {

    /** @return imágenes de la galería de la sucursal. */
    List<Imagen> findBySucursal(Sucursal sucursal);

    /** @return cantidad de imágenes en la galería de la sucursal. */
    long countBySucursal(Sucursal sucursal);

    /**
     * Cuenta cuántas filas con ese public_id siguen en uso. Consulta nativa
     * porque la posesión se reparte entre cuatro tablas: la propia imagen
     * (galería), usuarios, sucursales y servicios (foto principal).
     *
     * @param publicId identificador del recurso en Cloudinary
     * @return cantidad de referencias activas; 0 significa que es huérfana
     */
    @Query(value = """
            SELECT COUNT(*) FROM imagenes i WHERE i.public_id = :publicId AND (
                    i.sucursal_id IS NOT NULL
                    OR EXISTS (SELECT 1 FROM usuarios u WHERE u.imagen_id = i.id)
                    OR EXISTS (SELECT 1 FROM sucursales s WHERE s.imagen_id = i.id)
                    OR EXISTS (SELECT 1 FROM servicios v WHERE v.imagen_id = i.id)
                )
            """, nativeQuery = true)
    long contarEnUsoPorPublicId(@Param("publicId") String publicId);

    /**
     * Borra las filas huérfanas con ese public_id. Excluye las imágenes de
     * galería (sucursal_id no nulo) y cualquiera referenciada como foto
     * principal por otra entidad.
     *
     * @param publicId identificador del recurso en Cloudinary
     * @return número de filas eliminadas
     */
    @Modifying
    @Transactional
    @Query(value = """
            DELETE FROM imagenes WHERE public_id = :publicId AND sucursal_id IS NULL
                AND NOT EXISTS (SELECT 1 FROM usuarios u WHERE u.imagen_id = imagenes.id)
                AND NOT EXISTS (SELECT 1 FROM sucursales s WHERE s.imagen_id = imagenes.id)
                AND NOT EXISTS (SELECT 1 FROM servicios v WHERE v.imagen_id = imagenes.id)
            """, nativeQuery = true)
    int eliminarHuerfanasPorPublicId(@Param("publicId") String publicId);

}


