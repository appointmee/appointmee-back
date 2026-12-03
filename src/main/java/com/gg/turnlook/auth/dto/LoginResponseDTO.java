package com.gg.turnlook.auth.dto;
import lombok.AllArgsConstructor;
import lombok.Data;
/**
 * Sesión devuelta tras iniciar sesión o renovar tokens.
 * El access token se usa en cada petición; el refresh token permite obtener uno nuevo sin volver a ingresar credenciales.
 */
@AllArgsConstructor @Data
public class LoginResponseDTO {
    /** JWT de acceso con el que se autorizan las peticiones. */
    private String token;
    /** Token opaco persistido que habilita la rotación de la sesión. */
    private String refreshToken;
    /** Segundos de validez del access token. */
    private long expiresIn;

    /**
     * Expone el access token con el nombre usado por clientes que esperan {@code accessToken}.
     *
     * @return el mismo valor que {@link #token}
     */
    public String getAccessToken() { return token; }
}
