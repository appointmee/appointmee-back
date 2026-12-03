package com.gg.turnlook.auth.jwt;

import com.gg.turnlook.features.usuario.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import java.util.List;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;




/**
 * Servicio de emisión y validación de JWT.
 * Genera tokens de acceso y de verificación de email firmados con HMAC, y expone utilidades
 * para validar tipo, expiración y claims relevantes para la sesión.
 */
@Service
public class JwtService {


    @Value("${jwt.secret}")
    private String secret;

    /** Duración del access token en segundos; por defecto 15 minutos. */
    @Value("${jwt.access-ttl-seconds:900}")
    private long ttlSeconds;

    /**
     * @return tiempo de vida configurado para access tokens, en segundos
     */
    public long getTtlSeconds() { return ttlSeconds; }

    /**
     * Construye la clave HMAC derivada del secreto configurado.
     *
     * @return clave de firma para JWT
     */
    private Key getSignKey(){
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }


    /**
     * Genera un access token para un usuario autenticado.
     * Incluye id, versión de credenciales y roles para que el filtro pueda validar revocación y autoridades.
     *
     * @param usuario usuario autenticado
     * @return JWT firmado de tipo acceso
     */
    public String generarToken(Usuario usuario){

        return Jwts.builder()
                .subject(usuario.getEmail())
                .claim("id", usuario.getId())
                .claim("type", "access")
                .claim("version", usuario.getCredencialesVersion())
                .claim("roles", usuario.getRoles().stream().map(r -> r.getNombre()).toList())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + ttlSeconds * 1000))
                .signWith(getSignKey())
                .compact();
    }

    /**
     * Parsea y verifica la firma de un JWT, devolviendo sus claims.
     *
     * @param token JWT firmado
     * @return claims contenidos en el token
     */
    private Claims leerTokenClaims(String token){

        return Jwts.parser()
                .verifyWith((SecretKey) getSignKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Genera un token temporal para el flujo de verificación de email.
     * Tiene tipo propio, jti aleatorio y vencimiento fijo de 15 minutos.
     *
     * @param usuario usuario pendiente de verificación
     * @return JWT de verificación de email
     */
    public String generarTokenVerificacion(Usuario usuario) {
        return Jwts.builder()
                .subject(usuario.getEmail())
                .claim("id", usuario.getId())
                .claim("version", usuario.getCredencialesVersion())
                .claim("type", "email-verification")
                .id(java.util.UUID.randomUUID().toString())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 900_000))
                .signWith(getSignKey()).compact();
    }

    /**
     * Valida que el token sea un JWT firmado de verificación de email.
     *
     * @param token JWT recibido
     * @return claims del token válido
     * @throws io.jsonwebtoken.JwtException si el tipo no corresponde a verificación de email
     */
    public Claims validarTokenVerificacion(String token) {
        Claims claims = leerTokenClaims(token);
        if (!"email-verification".equals(claims.get("type", String.class))) {
            throw new io.jsonwebtoken.JwtException("Tipo de token inválido");
        }
        return claims;
    }

    /**
     * Valida que el token sea un JWT firmado de acceso.
     *
     * @param token JWT recibido
     * @return claims del token válido
     * @throws io.jsonwebtoken.JwtException si el tipo no corresponde a acceso
     */
    public Claims validarAccessToken(String token) {
        Claims claims = leerTokenClaims(token);
        if (!"access".equals(claims.get("type", String.class))) {
            throw new io.jsonwebtoken.JwtException("Tipo de token inválido");
        }
        return claims;
    }

    /**
     * Extrae el subject del token, usado como email del usuario.
     *
     * @param token JWT firmado
     * @return email contenido en el subject
     */
    public String extraerEmail(String token){

        return leerTokenClaims(token).getSubject();
    }

    /**
     * Extrae el identificador de usuario desde el claim {@code id}.
     *
     * @param token JWT firmado
     * @return id del usuario
     */
    public Integer extraerId(String token){

        return leerTokenClaims(token).get("id",  Integer.class);
    }

    /**
     * Extrae los roles incluidos en el claim {@code roles}.
     *
     * @param token JWT firmado
     * @return lista de nombres de rol
     */
    public List<String> extraerRoles(String token){

        return leerTokenClaims(token).get("roles", List.class);
    }

    /**
     * Indica si el token no está expirado según su claim de expiración.
     *
     * @param token JWT firmado
     * @return {@code true} si el token aún no venció
     */
    public boolean tokenValido(String token){

        return !estaExpirado(token);
    }

    /**
     * Evalúa la expiración del token contra la fecha actual.
     *
     * @param token JWT firmado
     * @return {@code true} si el token ya venció
     */
    public boolean estaExpirado(String token){

        return leerTokenClaims(token).getExpiration().before(new Date());
    }

}
