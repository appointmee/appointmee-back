package com.gg.turnlook.features.imagen;

import com.gg.turnlook.common.exception.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Autoriza el descarte de imágenes subidas pero aún no asociadas a una entidad.
 * El token es un HMAC-SHA256 con vencimiento de 30 minutos calculado sobre
 * vencimiento, usuario y public_id; evita que un cliente borre imágenes de otro
 * usuario o recursos que ya están en uso.
 */
@Service
public class ImagenPendienteService {

    /** Media hora de vigencia para cancelar una subida pendiente. */
    private static final long VIGENCIA_SEGUNDOS = 30 * 60;

    private final ImagenRepository imagenRepository;
    private final ImagenCloudinaryService cloudinaryService;
    private final byte[] clave;

    /**
     * @param imagenRepository repositorio para comprobar si la imagen está en uso
     * @param cloudinaryService servicio que valida el public_id y borra el archivo
     * @param apiSecret secreto usado como clave del HMAC
     */
    public ImagenPendienteService(
            ImagenRepository imagenRepository,
            ImagenCloudinaryService cloudinaryService,
            @Value("${cloudinary.api-secret:}") String apiSecret
    ) {
        this.imagenRepository = imagenRepository;
        this.cloudinaryService = cloudinaryService;
        this.clave = apiSecret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * @param publicId identificador de la imagen recién subida
     * @param usuario correo de la sesión autenticada
     * @return token con vencimiento y firma, para autorizar el descarte
     * @throws BadRequestException si falta la clave, el usuario o el public_id no es propio
     */
    public String crearToken(String publicId, String usuario) {
        if (clave.length == 0 || !cloudinaryService.esImagenPropia(publicId)
                || usuario == null || usuario.isBlank()) {
            throw new BadRequestException("No se pudo autorizar la imagen subida");
        }
        long vencimiento = Instant.now().getEpochSecond() + VIGENCIA_SEGUNDOS;
        return vencimiento + "." + firmar(publicId, usuario, vencimiento);
    }

    /**
     * Valida el token con comparación de tiempo constante y borra la imagen
     * solo si no quedó referenciada por ninguna entidad.
     *
     * @param publicId identificador de la imagen a descartar
     * @param token autorización devuelta al subir
     * @param usuario correo de la sesión autenticada
     * @throws BadRequestException si el token está mal formado, venció o no coincide
     */
    public void descartar(String publicId, String token, String usuario) {
        if (token == null || usuario == null || !cloudinaryService.esImagenPropia(publicId)) {
            throw new BadRequestException("No se puede descartar esta imagen");
        }
        int separador = token.indexOf('.');
        if (separador < 1 || separador == token.length() - 1) {
            throw new BadRequestException("La autorización de la imagen es inválida");
        }

        try {
            long vencimiento = Long.parseLong(token.substring(0, separador));
            byte[] recibida = Base64.getUrlDecoder().decode(token.substring(separador + 1));
            byte[] esperada = Base64.getUrlDecoder().decode(firmar(publicId, usuario, vencimiento));
            if (vencimiento < Instant.now().getEpochSecond()
                    || !MessageDigest.isEqual(recibida, esperada)) {
                throw new BadRequestException("La autorización de la imagen venció o es inválida");
            }
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("La autorización de la imagen es inválida");
        }

        // La imagen puede haberse asociado a una entidad después de la subida;
        // en ese caso se conserva aunque el token sea válido.
        if (imagenRepository.contarEnUsoPorPublicId(publicId) == 0) {
            cloudinaryService.eliminar(publicId);
            imagenRepository.eliminarHuerfanasPorPublicId(publicId);
        }
    }

    /**
     * Firma vencimiento, usuario y public_id con la clave de la API de
     * Cloudinary. La comparación se hace en Base64 para transportar el token
     * en una cadena sin caracteres problemáticos.
     *
     * @return firma codificada en Base64 URL sin padding
     */
    private String firmar(String publicId, String usuario, long vencimiento) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave, "HmacSHA256"));
            String contenido = vencimiento + "\n" + usuario + "\n" + publicId;
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal(contenido.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo firmar la autorización de la imagen", e);
        }
    }
}
