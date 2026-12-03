package com.gg.turnlook.features.imagen;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.imagen.dto.ImagenResponseDTO;
import com.gg.turnlook.features.imagen.dto.ImagenSubidaDTO;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.usuario.Usuario;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;




/**
 * Ciclo de vida de las imágenes: alta de fotos de perfil y galería, reemplazo,
 * borrado y limpieza de archivos de Cloudinary. Antes de borrar un archivo se
 * comprueba que ninguna entidad siga referenciando su public_id.
 */
@Service
public class ImagenService {


    private final ImagenRepository imagenRepo;
    private final ImagenCloudinaryService cloudinaryService;


    public ImagenService(ImagenRepository imagenRepo, ImagenCloudinaryService cloudinaryService){
        this.imagenRepo = imagenRepo;
        this.cloudinaryService = cloudinaryService;
    }




    /**
     * Agrega una imagen a la galería de una sucursal sin public_id de Cloudinary.
     *
     * @param sucursal sucursal propietaria de la imagen
     * @param url URL de la imagen
     */
    public void crearImagenSucursal(Sucursal sucursal, String url){
        crearImagenSucursal(sucursal, url, null);
    }

    /**
     * Agrega una imagen a la galería de una sucursal, validando que el
     * public_id pertenezca a AppointMee y coincida con la URL.
     *
     * @param sucursal sucursal propietaria de la imagen
     * @param url URL de la imagen
     * @param publicId identificador del recurso en Cloudinary, o null
     */
    public void crearImagenSucursal(Sucursal sucursal, String url, String publicId){
        String imagenPublicId = validarPublicId(publicId);
        validarUrlParaPublicId(url, imagenPublicId);

        Imagen imagen = new Imagen();
        imagen.setSucursal(sucursal);
        imagen.setUrl(url);
        imagen.setPublicId(imagenPublicId);

        imagenRepo.save(imagen);
    }

    /**
     * Sube una imagen a Cloudinary y la asocia a la galería de la sucursal. Si
     * falla la persistencia, elimina el archivo recién subido para no dejar
     * recursos huérfanos.
     *
     * @param sucursal sucursal propietaria de la imagen
     * @param archivo imagen a subir
     * @return id y URL de la imagen creada
     */
    public ImagenResponseDTO subirImagenSucursal(Sucursal sucursal, MultipartFile archivo){
        ImagenSubidaDTO subida = cloudinaryService.subir(archivo, ImagenCloudinaryTipo.GALERIA);
        try {
            Imagen imagen = new Imagen();
            imagen.setSucursal(sucursal);
            imagen.setUrl(subida.url());
            imagen.setPublicId(subida.publicId());
            imagenRepo.saveAndFlush(imagen);
            return new ImagenResponseDTO(imagen.getId(), imagen.getFotoValida());
        } catch (RuntimeException error) {
            try {
                cloudinaryService.eliminar(subida.publicId());
            } catch (RuntimeException limpieza) {
                error.addSuppressed(limpieza);
            }
            throw error;
        }
    }


    /**
     * @param url URL de la foto, o null si todavía no hay imagen
     * @return la entidad Imagen creada
     */
    public Imagen crearFotoPerfil(String url){
        return crearFotoPerfil(url, null);
    }

    /**
     * Crea una entidad Imagen reutilizable como foto de perfil de usuario,
     * sucursal o servicio; no la asocia a ninguna de esas entidades.
     *
     * @param url URL de la foto, o null si todavía no hay imagen
     * @param publicId identificador del recurso en Cloudinary, o null
     * @return la entidad Imagen persistida
     */
    public Imagen crearFotoPerfil(String url, String publicId){
        String imagenPublicId = validarPublicId(publicId);
        validarUrlParaPublicId(url, imagenPublicId);

        Imagen imagen = new Imagen();

        if(url != null && !url.isBlank()){
            imagen.setUrl(url);
        }
        imagen.setPublicId(imagenPublicId);

        return imagenRepo.save(imagen);
    }


    /**
     * Quita la foto del usuario y elimina el archivo de Cloudinary solo si no
     * queda referenciado por otra entidad.
     *
     * @param usuario usuario cuya foto se elimina
     */
    @Transactional
    public void eliminarFotoPerfilUsuario(Usuario usuario){

        Imagen imagen = usuario.getFotoPerfil();

        if(imagen == null) return;

        String publicIdAnterior = imagen.getPublicId();
        imagen.setUrl(null);
        imagen.setPublicId(null);

        imagenRepo.saveAndFlush(imagen);
        eliminarArchivoSinUso(publicIdAnterior);
    }


    /**
     * @param usuario usuario cuya foto se cambia
     * @param url nueva URL de la foto
     */
    @Transactional
    public void cambiarFotoPerfilUsuario(Usuario usuario, String url){
        cambiarFotoPerfilUsuario(usuario, url, null);
    }

    /**
     * Reemplaza la foto del usuario o crea una si todavía no tiene.
     *
     * @param usuario usuario cuya foto se cambia
     * @param url nueva URL de la foto
     * @param publicId identificador del recurso en Cloudinary, o null
     */
    @Transactional
    public void cambiarFotoPerfilUsuario(Usuario usuario, String url, String publicId){

        Imagen imagen = usuario.getFotoPerfil();

        if(imagen == null){
            imagen = crearFotoPerfil(url, publicId);
            usuario.setFotoPerfil(imagen);
            return;
        }

        reemplazarImagen(imagen, url, publicId);
    }


    /**
     * @param sucursal sucursal cuya foto se cambia
     * @param url nueva URL de la foto
     */
    @Transactional
    public void cambiarFotoPerfilSucursal(Sucursal sucursal, String url){
        cambiarFotoPerfilSucursal(sucursal, url, null);
    }

    /**
     * Reemplaza la foto principal de la sucursal o crea una si no tiene.
     *
     * @param sucursal sucursal cuya foto se cambia
     * @param url nueva URL de la foto
     * @param publicId identificador del recurso en Cloudinary, o null
     */
    @Transactional
    public void cambiarFotoPerfilSucursal(Sucursal sucursal, String url, String publicId){

        Imagen imagen = sucursal.getFotoPerfil();

        if(imagen == null){
            imagen = crearFotoPerfil(url, publicId);
            sucursal.setFotoPerfil(imagen);
            return;
        }

        reemplazarImagen(imagen, url, publicId);
    }


    /**
     * @param servicio servicio cuya foto se cambia
     * @param url nueva URL de la foto
     */
    @Transactional
    public void cambiarFotoPerfilServicio(Servicio servicio, String url){
        cambiarFotoPerfilServicio(servicio, url, null);
    }

    /**
     * Reemplaza la foto del servicio o crea una si no tiene.
     *
     * @param servicio servicio cuya foto se cambia
     * @param url nueva URL de la foto
     * @param publicId identificador del recurso en Cloudinary, o null
     */
    @Transactional
    public void cambiarFotoPerfilServicio(Servicio servicio, String url, String publicId){

        Imagen imagen = servicio.getFotoPerfil();

        if(imagen == null){
            imagen = crearFotoPerfil(url, publicId);
            servicio.setFotoPerfil(imagen);
            return;
        }

        reemplazarImagen(imagen, url, publicId);
    }


    /**
     * @param sucursal sucursal de la que se listan las imágenes
     * @return id y URL de cada imagen de su galería
     */
    public List<ImagenResponseDTO> listarImagenesPorSucursal(Sucursal sucursal){

        return imagenRepo.findBySucursal(sucursal).stream()
                .map(img -> new ImagenResponseDTO(img.getId(), img.getFotoValida()))
                .toList();
    }


    /**
     * @param sucursal sucursal a consultar
     * @return cantidad de imágenes de su galería
     */
    public long cuantasImagenesPorSucursal(Sucursal sucursal){

        return imagenRepo.countBySucursal(sucursal);
    }


    /**
     * @param imagenId identificador de la imagen
     * @return la imagen encontrada
     * @throws NotFoundException si el id no existe
     */
    public Imagen listarImagenPorId(Integer imagenId){

        return imagenRepo.findById(imagenId)
                .orElseThrow(() -> new NotFoundException("No se encontró la imagen"));
    }


    /**
     * Elimina una imagen de la base y, si su public_id no está en uso, también
     * el archivo en Cloudinary.
     *
     * @param imagen imagen a eliminar
     */
    @Transactional
    public void eliminarImagen(Imagen imagen){
        String publicId = imagen.getPublicId();
        imagenRepo.delete(imagen);
        imagenRepo.flush();
        eliminarArchivoSinUso(publicId);
    }

    /**
     * Actualiza la URL y el public_id de una imagen existente. Si no se envía
     * public_id, solo se admite el cambio cuando la URL no varía; así se evita
     * borrar un archivo que no se puede identificar en Cloudinary.
     *
     * @param imagen imagen a actualizar
     * @param url nueva URL
     * @param publicId nuevo identificador de Cloudinary, o null
     * @throws BadRequestException si cambia la URL sin public_id
     */
    private void reemplazarImagen(Imagen imagen, String url, String publicId) {
        String publicIdNuevo = validarPublicId(publicId);
        validarUrlParaPublicId(url, publicIdNuevo);
        String publicIdAnterior = imagen.getPublicId();

        if (publicIdNuevo == null) {
            if (url.equals(imagen.getUrl())) {
                publicIdNuevo = publicIdAnterior;
            } else {
                throw new BadRequestException("Se requiere el public_id para cambiar la imagen");
            }
        }

        imagen.setUrl(url);
        imagen.setPublicId(publicIdNuevo);
        imagenRepo.saveAndFlush(imagen);

        if (publicIdAnterior != null && !publicIdAnterior.equals(publicIdNuevo)) {
            eliminarArchivoSinUso(publicIdAnterior);
        }
    }

    /**
     * Elimina el archivo de Cloudinary únicamente cuando ninguna fila de
     * imagenes con ese public_id sigue referenciada por una sucursal, usuario,
     * sucursal principal o servicio.
     *
     * @param publicId identificador del archivo, o null si no hay nada que borrar
     */
    private void eliminarArchivoSinUso(String publicId) {
        if (publicId != null && !publicId.isBlank()
                && imagenRepo.contarEnUsoPorPublicId(publicId) == 0) {
            cloudinaryService.eliminar(publicId);
        }
    }

    /**
     * Elimina una imagen huérfana de Cloudinary y de la base de datos. Solo se
     * puede eliminar si pertenece a AppointMee y ninguna entidad la referencia.
     *
     * @param publicId identificador del recurso en Cloudinary
     * @throws BadRequestException si falta el public_id, no es propio o está en uso
     */
    public void eliminarImagenHuérfana(String publicId) {
        if (publicId == null || publicId.isBlank()) {
            throw new BadRequestException("Se requiere el public_id de la imagen");
        }
        if (!cloudinaryService.esImagenPropia(publicId)) {
            throw new BadRequestException("El public_id no pertenece a AppointMee");
        }
        if (imagenRepo.contarEnUsoPorPublicId(publicId) > 0) {
            throw new BadRequestException("La imagen está en uso, no se puede eliminar");
        }
        cloudinaryService.eliminar(publicId);
        imagenRepo.eliminarHuerfanasPorPublicId(publicId);
    }

    /**
     * @param publicId identificador recibido del cliente, o null
     * @return el identificador normalizado, o null si no se envió
     * @throws BadRequestException si no pertenece a AppointMee
     */
    private String validarPublicId(String publicId) {
        if (publicId == null || publicId.isBlank()) {
            return null;
        }
        if (!cloudinaryService.esImagenPropia(publicId)) {
            throw new BadRequestException("El public_id no corresponde a una imagen de AppointMee");
        }
        return publicId;
    }

    /**
     * Comprueba longitud, coherencia URL/public_id y que ambos apunten al
     * mismo recurso de Cloudinary.
     *
     * @param url URL propuesta, o null
     * @param publicId identificador validado, o null
     * @throws BadRequestException si la URL es demasiado larga, falta con
     *         public_id o no coincide con el recurso
     */
    private void validarUrlParaPublicId(String url, String publicId) {
        if (url != null && url.length() > 1000) {
            throw new BadRequestException("La URL de la imagen no puede superar los 1000 caracteres");
        }
        if (publicId != null && (url == null || url.isBlank())) {
            throw new BadRequestException("La URL de la imagen es obligatoria junto con su public_id");
        }
        if (publicId != null) cloudinaryService.validarReferencia(url, publicId);
    }

}
