package com.gg.turnlook.auth;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;
/**
 * Utilidad para generar tokens opacos seguros y calcular su hash persistible.
 * Los tokens se envían al cliente; en base de datos se guarda solo el hash SHA-256 para reducir el impacto ante exposición.
 */
public final class TokenSeguro {
    private static final SecureRandom RANDOM = new SecureRandom();
    private TokenSeguro() {}

    /**
     * Genera un token aleatorio URL-safe de 32 bytes.
     *
     * @return token codificado en Base64 URL sin padding
     */
    public static String generar() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Calcula el hash SHA-256 hexadecimal de un token.
     *
     * @param token valor original del token
     * @return hash hexadecimal para persistencia o comparación
     * @throws IllegalStateException si el algoritmo SHA-256 no está disponible en la JVM
     */
    public static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
