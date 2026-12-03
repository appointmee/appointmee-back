package com.gg.turnlook.auth.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;





/**
 * Maneja solicitudes a recursos protegidos cuando no hay autenticación válida.
 * Responde con HTTP 401 para indicar que el cliente debe autenticarse.
 */
@Component
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    /**
     * Escribe la respuesta de autenticación requerida.
     *
     * @param request request actual
     * @param response response donde se escribe el error
     * @param authException excepción de autenticación lanzada por Spring Security
     * @throws IOException si no se puede escribir la respuesta
     */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {

        response.setStatus(401);
        response.setContentType("text/plain");

        response.getWriter().write("No estas logeado");
    }
}
