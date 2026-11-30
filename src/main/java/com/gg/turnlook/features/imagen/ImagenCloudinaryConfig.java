package com.gg.turnlook.features.imagen;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registra el cliente de Cloudinary usado por el servicio de imágenes. */
@Configuration
public class ImagenCloudinaryConfig {

    /**
     * @param cloudName nombre de la nube
     * @param apiKey clave de la API
     * @param apiSecret secreto de la API
     * @return cliente configurado con esas credenciales
     */
    @Bean
    public Cloudinary cloudinary(
            @Value("${cloudinary.cloud-name:}") String cloudName,
            @Value("${cloudinary.api-key:}") String apiKey,
            @Value("${cloudinary.api-secret:}") String apiSecret
    ) {
        return new Cloudinary(ObjectUtils.asMap(
                "cloud_name", cloudName,
                "api_key", apiKey,
                "api_secret", apiSecret
        ));
    }
}
