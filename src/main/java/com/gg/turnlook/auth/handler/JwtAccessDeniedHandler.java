package com.gg.turnlook.auth.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;





/**
 * Maneja accesos autenticados que no tienen permisos suficientes.
 * Responde con HTTP 403 y un mensaje simple para que Spring Security no delegue en el manejo por defecto.
 */
@Component
public class JwtAccessDeniedHandler implements AccessDeniedHandler {

    /**
     * Escribe la respuesta de acceso denegado.
     *
     * @param request request actual
     * @param response response donde se escribe el error
     * @param accessDeniedException excepción de autorización lanzada por Spring Security
     * @throws IOException si no se puede escribir la respuesta
     */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("text/plain");

        response.getWriter().write("No tenes permisos");
    }
}
