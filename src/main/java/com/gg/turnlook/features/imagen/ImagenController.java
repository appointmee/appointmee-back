package com.gg.turnlook.features.imagen;

import com.gg.turnlook.features.imagen.dto.ImagenCancelacionDTO;
import com.gg.turnlook.features.imagen.dto.ImagenSubidaDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.multipart.MultipartFile;

/**
 * Endpoints autenticados de subida, cancelación y limpieza de imágenes. La
 * subida devuelve un token de cancelación para deshacerla si el formulario se
 * abandona antes de guardar la entidad.
 */
@RestController
@RequestMapping("/imagenes")
public class ImagenController {

    private final ImagenCloudinaryService imagenCloudinaryService;
    private final ImagenPendienteService imagenPendienteService;
    private final ImagenService imagenService;

    public ImagenController(ImagenCloudinaryService imagenCloudinaryService,
                            ImagenPendienteService imagenPendienteService,
                            ImagenService imagenService) {
        this.imagenCloudinaryService = imagenCloudinaryService;
        this.imagenPendienteService = imagenPendienteService;
        this.imagenService = imagenService;
    }

    /**
     * Sube el archivo a Cloudinary y emite el token de cancelación. Si falla la
     * generación del token, borra el archivo recién subido.
     *
     * @param archivo imagen a subir
     * @param tipo carpeta destino en Cloudinary
     * @param usuario correo de la sesión autenticada
     * @return URL, public_id, nombre y token de cancelación
     */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/upload")
    public ResponseEntity<ImagenSubidaDTO> subir(
            @RequestParam("file") MultipartFile archivo,
            @RequestParam ImagenCloudinaryTipo tipo,
            @AuthenticationPrincipal String usuario
    ) {
        ImagenSubidaDTO subida = imagenCloudinaryService.subir(archivo, tipo);
        try {
            String token = imagenPendienteService.crearToken(subida.publicId(), usuario);
            return ResponseEntity.ok(new ImagenSubidaDTO(
                    subida.url(), subida.publicId(), subida.nombreArchivo(), token));
        } catch (RuntimeException error) {
            try { imagenCloudinaryService.eliminar(subida.publicId()); }
            catch (RuntimeException limpieza) { error.addSuppressed(limpieza); }
            throw error;
        }
    }

    /**
     * Descarta una subida pendiente previa validación del token.
     *
     * @param imagen public_id y token devueltos por la subida
     * @param usuario correo de la sesión autenticada
     * @return 204 No Content
     */
    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/upload")
    public ResponseEntity<Void> descartar(
            @RequestBody ImagenCancelacionDTO imagen,
            @AuthenticationPrincipal String usuario
    ) {
        imagenPendienteService.descartar(imagen.publicId(), imagen.tokenCancelacion(), usuario);
        return ResponseEntity.noContent().build();
    }

    /**
     * Elimina una imagen que quedó sin uso después de un reemplazo.
     *
     * @param publicId identificador del recurso en Cloudinary
     * @return 204 No Content
     */
    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/huérfana")
    public ResponseEntity<Void> eliminarHuérfana(
            @RequestParam String publicId
    ) {
        imagenService.eliminarImagenHuérfana(publicId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Convierte errores de enlace de parámetros y del cuerpo en 400 con un
     * mensaje uniforme, sin exponer detalles de la petición.
     *
     * @param error excepción de Spring capturada para este controlador
     * @return 400 Bad Request con el mensaje de datos inválidos
     */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<String> datosInvalidos(Exception error) {
        return ResponseEntity.badRequest().body("Los datos de la imagen son inválidos o están incompletos");
    }
}
