package com.gg.turnlook.features.chat.ws;

import com.gg.turnlook.auth.jwt.JwtService;
import com.gg.turnlook.features.chat.ChatAccesoService;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.AllArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Autentica el frame CONNECT con el JWT y valida la participación antes de
 * permitir SUBSCRIBE o SEND en un canal de conversación.
 *
 * <p>La seguridad HTTP no cubre estos frames: el token viaja en la cabecera nativa
 * Authorization del CONNECT y la identidad se guarda en la sesión STOMP. De ahí en
 * adelante, toda operación sobre un destino de conversación comprueba la pertenencia
 * del usuario; no basta con tener un token válido.</p>
 */
@AllArgsConstructor
@Component
public class JwtChannelInterceptor implements ChannelInterceptor {

    /** Email autenticado, guardado en los atributos de la sesión STOMP. */
    static final String ATRIBUTO_EMAIL = "chat.email";
    /** Extrae el id de conversación tanto de destinos de envío (/app) como de suscripción (/topic). */
    private static final Pattern DESTINO_CONVERSACION =
            Pattern.compile("/(?:app|topic)/conversaciones/(\\d+)");
    /** Canal privado de notificaciones resuelto por el Principal autenticado. */
    private static final String DESTINO_NOTIFICACIONES = "/user/queue/notificaciones";
    private static final String PREFIJO_NOTIFICACIONES_LEGACY = "/topic/notificaciones/";

    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepo;
    private final ChatAccesoService acceso;

    /**
     * Intercepta cada frame: autentica el CONNECT y comprueba permisos en SUBSCRIBE y SEND.
     * Los comandos restantes (DISCONNECT, ACK, heartbeats) pasan sin cambio.
     *
     * @param message frame STOMP entrante
     * @param channel canal por el que viaja el frame
     * @return el frame original, con el Principal asignado en CONNECT
     * @throws AccessDeniedException si falta autenticación o el usuario no es participante
     */
    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompCommand comando = StompHeaderAccessor.getCommand(message.getHeaders());
        if (comando != StompCommand.CONNECT && comando != StompCommand.SUBSCRIBE && comando != StompCommand.SEND) {
            return message;
        }

        // El accessor original de CONNECT conserva el callback de usuario de la sesión.
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            throw new AccessDeniedException("No se pudo recuperar el contexto STOMP");
        }

        if (comando == StompCommand.CONNECT) {
            autenticar(accessor);
            return message;
        }
        String email = emailDe(accessor);
        if (email == null) {
                throw new AccessDeniedException("Sesión WebSocket no autenticada");
        }
        // El destino privado se resuelve mediante el Principal autenticado; nunca se
        // acepta un email o identificador de usuario en la URL del canal.
        if (DESTINO_NOTIFICACIONES.equals(accessor.getDestination())) {
            return message;
        }
        if (accessor.getDestination() != null
                && accessor.getDestination().startsWith(PREFIJO_NOTIFICACIONES_LEGACY)) {
            throw new AccessDeniedException("El canal de notificaciones no es válido");
        }
        // Validar la participación aquí evita suscribirse a un tema ajeno o inyectar mensajes
        // en una conversación en la que el usuario no fue habilitado.
        Integer conversacionId = extraerConversacionId(accessor.getDestination());
        if (conversacionId != null && !acceso.esParticipante(conversacionId, email)) {
                throw new AccessDeniedException("No sos participante de esta conversación");
        }

        return message;
    }

    /**
     * Valida el access token del CONNECT y lo canjea por una identidad STOMP.
     * Además del token, comprueba que el usuario siga activo, con email verificado y
     * con la misma versión de credenciales del token, para rechazar sesiones revocadas.
     *
     * @param accessor accessor original con las cabeceras nativas y los atributos de sesión
     * @throws AccessDeniedException si el token falta, es inválido o la sesión fue revocada
     */
    private void autenticar(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new AccessDeniedException("Falta el token en el frame CONNECT");
        }

        String token = header.substring(7).trim();
        Claims claims;
        try {
            claims = jwtService.validarAccessToken(token);
        } catch (JwtException | IllegalArgumentException e) {
            throw new AccessDeniedException("Token inválido o vencido");
        }

        String email = claims.getSubject();
        Usuario usuario = usuarioRepo.findByEmailAndActivoTrue(email)
                .orElseThrow(() -> new AccessDeniedException("Usuario no disponible"));
        if (!usuario.isEmailVerificado()) {
            throw new AccessDeniedException("Email no verificado");
        }
        // Comparar la versión de credenciales invalida tokens emitidos antes de un cambio
        // de password o de roles, aunque todavía no hayan vencido.
        if (!usuario.getId().equals(claims.get("id", Integer.class))
                || !Integer.valueOf(usuario.getCredencialesVersion())
                        .equals(claims.get("version", Integer.class))) {
            throw new AccessDeniedException("Sesión revocada");
        }

        Map<String, Object> atributos = accessor.getSessionAttributes();
        if (atributos != null) {
            atributos.put(ATRIBUTO_EMAIL, email);
        }
        accessor.setUser(new UsernamePasswordAuthenticationToken(email, null, List.of()));
    }

    /**
     * Obtiene la identidad del frame ya autenticado. Se conserva el atributo de sesión
     * como respaldo para frames cuyo principal no fue propagado al accessor.
     *
     * @param accessor accessor del frame entrante
     * @return email autenticado, o {@code null} si la sesión no fue autenticada
     */
    private String emailDe(StompHeaderAccessor accessor) {
        if (accessor.getUser() != null) {
            return accessor.getUser().getName();
        }
        Map<String, Object> atributos = accessor.getSessionAttributes();
        return atributos == null ? null : (String) atributos.get(ATRIBUTO_EMAIL);
    }

    /**
     * Extrae el id de conversación de los destinos que deben controlarse.
     *
     * @param destino destino STOMP del frame
     * @return id de conversación, o {@code null} si el destino no es de un chat
     */
    private Integer extraerConversacionId(String destino) {
        if (destino == null) {
            return null;
        }
        Matcher matcher = DESTINO_CONVERSACION.matcher(destino);
        return matcher.find() ? Integer.valueOf(matcher.group(1)) : null;
    }

}
