package com.gg.turnlook.auth.jwt;
import com.gg.turnlook.features.usuario.*;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import lombok.RequiredArgsConstructor;
/**
 * Filtro de autenticación JWT ejecutado una vez por request.
 * Valida access tokens, reconstruye el contexto de seguridad y aplica reglas especiales para
 * rutas públicas de autenticación y lecturas públicas tolerantes a tokens inválidos o vencidos.
 */
@Component @RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {
    // Lecturas públicas cuyo contenido no depende de la sesión: un token vencido no debe impedirlas,
    // pero un token válido debe seguir resolviendo el usuario para personalizaciones asociadas.
    private static final java.util.Set<String> LECTURAS_PUBLICAS =
            java.util.Set.of("/sucursales/recomendaciones");

    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepo;

    /**
     * Determina si la ruta es una lectura pública que puede continuar sin autenticación ante token inválido.
     *
     * @param path ruta del servlet
     * @return {@code true} si la ruta admite acceso anónimo ante falla de token
     */
    private boolean esLecturaPublica(String path) {
        if (LECTURAS_PUBLICAS.contains(path)) return true;
        return path != null && path.matches("^/servicios/\\d+/empleados-habilitados$");
    }

    /**
     * Resuelve la autenticación del request a partir del header Bearer.
     * Omite la validación en flujos públicos de credenciales para que un access token vencido no bloquee login/registro/recuperación.
     * Para tokens presentes, valida firma, tipo, usuario activo, verificación de email y versión de credenciales;
     * si la validación falla, responde 401 salvo en lecturas públicas tolerantes.
     *
     * @param request request HTTP actual
     * @param response response HTTP actual
     * @param chain cadena de filtros
     * @throws ServletException si la cadena de filtros falla
     * @throws IOException si no se puede escribir la respuesta de error
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        if (java.util.Set.of("/auth/login", "/auth/register", "/auth/refresh", "/auth/forgot-password",
                "/auth/reset-password", "/auth/reset-password/validate", "/auth/send-verification", "/auth/verify-email", "/auth/verification-status", "/auth/complete-verification", "/usuarios/inicio-sesion", "/usuarios/crear").contains(path)) {
            chain.doFilter(request, response); return;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) { chain.doFilter(request, response); return; }
        try {
            Claims claims = jwtService.validarAccessToken(header.substring(7).trim());
            Usuario usuario = usuarioRepo.findByEmailAndActivoTrue(claims.getSubject())
                    .orElseThrow(() -> new JwtException("Usuario no disponible"));
            if (!usuario.isEmailVerificado()) throw new JwtException("Email no verificado");
            // El id y la versión de credenciales invalidan tokens antiguos ante cambios de cuenta o contraseña.
            if (!usuario.getId().equals(claims.get("id", Integer.class)) ||
                    !Integer.valueOf(usuario.getCredencialesVersion()).equals(claims.get("version", Integer.class))) {
                throw new JwtException("Sesion revocada");
            }
            var roles = usuario.getRoles().stream()
                    .map(r -> new SimpleGrantedAuthority("ROLE_" + r.getRol().name())).toList();
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(usuario.getEmail(), null, roles));
        } catch (JwtException | IllegalArgumentException e) {
            SecurityContextHolder.clearContext();
            if (esLecturaPublica(path)) {
                chain.doFilter(request, response);
                return;
            }
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":\"Token invalido, vencido o revocado\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}