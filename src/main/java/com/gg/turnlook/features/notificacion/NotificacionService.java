package com.gg.turnlook.features.notificacion;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.common.exception.UnauthorizedException;
import com.gg.turnlook.features.notificacion.dto.ContadorNoLeidasDTO;
import com.gg.turnlook.features.notificacion.dto.NotificacionDTO;
import com.gg.turnlook.features.notificacion.dto.PaginaNotificacionesDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import java.time.LocalDateTime;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reglas de negocio de las notificaciones in-app.
 */
@Service
@RequiredArgsConstructor
public class NotificacionService {

    public static final int TAMANO_MAXIMO = 10;
    public static final int TAMANO_DEFECTO = TAMANO_MAXIMO;

    private static final int LONGITUD_TITULO = 120;
    private static final int LONGITUD_MENSAJE = 500;

    private final NotificacionRepository notificacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final RealtimeOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public PaginaNotificacionesDTO listar(String email, Boolean leida, int pagina, int tamano) {
        return listar(email, null, leida, pagina, tamano);
    }

    @Transactional(readOnly = true)
    public PaginaNotificacionesDTO listar(String email, TipoNotificacion tipo, Boolean leida,
                                          int pagina, int tamano) {
        String autenticado = emailAutenticado(email);
        Pageable paginacion = PageRequest.of(Math.max(pagina, 0), tamanoValido(tamano));

        Page<Notificacion> resultado =
                notificacionRepository.listarPorUsuario(autenticado, tipo, leida, paginacion);

        return new PaginaNotificacionesDTO(
                resultado.getContent().stream().map(this::aDTO).toList(),
                resultado.getNumber(),
                resultado.getSize(),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                notificacionRepository.contarNoLeidas(autenticado));
    }

    @Transactional
    public ContadorNoLeidasDTO marcarLeida(String email, Integer id) {
        String autenticado = emailAutenticado(email);
        if (id == null || id <= 0) {
            throw new BadRequestException("El identificador de la notificación no es válido");
        }

        Notificacion notificacion = notificacionRepository
                .findByIdAndUsuarioEmail(id, autenticado)
                .orElseThrow(() -> new NotFoundException("Notificación no encontrada"));

        if (!notificacion.isLeida()) {
            notificacion.setLeida(true);
            notificacionRepository.save(notificacion);
        }

        return new ContadorNoLeidasDTO(notificacionRepository.contarNoLeidas(autenticado));
    }

    @Transactional
    public ContadorNoLeidasDTO marcarTodasLeidas(String email, TipoNotificacion tipo) {
        String autenticado = emailAutenticado(email);
        notificacionRepository.marcarTodasLeidas(autenticado, tipo);
        return new ContadorNoLeidasDTO(notificacionRepository.contarNoLeidas(autenticado));
    }

    @Transactional(readOnly = true)
    public ContadorNoLeidasDTO contarNoLeidas(String email) {
        return new ContadorNoLeidasDTO(
                notificacionRepository.contarNoLeidas(emailAutenticado(email)));
    }

    @Transactional
    public NotificacionDTO registrar(String email, TipoNotificacion tipo,
                                     String titulo, String mensaje,
                                     TipoDestinoNotificacion destinoTipo, Integer destinoId,
                                     Integer sucursalId) {
        String destinatario = emailDestino(email);
        validarDatos(tipo, titulo, mensaje, destinoTipo, destinoId);
        Usuario usuario = usuarioRepository.findByEmailAndActivoTrue(destinatario)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        return guardar(usuario, tipo, titulo, mensaje, destinoTipo, destinoId, sucursalId);
    }

    /**
     * Guarda el aviso en la misma transacción que el cambio de negocio.
     * El índice por destinatario y evento resuelve los reintentos concurrentes en el INSERT.
     */
    @Transactional
    public NotificacionDTO registrarSiNoExiste(Usuario usuario, TipoNotificacion tipo,
                                               String titulo, String mensaje,
                                               TipoDestinoNotificacion destinoTipo, Integer destinoId,
                                               Integer sucursalId, String claveEvento) {
        validar(usuario, tipo, titulo, mensaje, destinoTipo, destinoId);
        if (claveEvento == null || claveEvento.isBlank()) {
            throw new BadRequestException("La clave del evento es obligatoria");
        }
        String clave = claveEvento.trim();
        int insertadas = notificacionRepository.insertarSiNoExiste(usuario.getId(), tipo.name(),
                titulo.trim(), mensaje.trim(), LocalDateTime.now(),
                destinoTipo == null ? null : destinoTipo.name(), destinoId,
                sucursalId != null && sucursalId > 0 ? sucursalId : null, clave);
        Notificacion persistida = notificacionRepository.findByUsuarioIdAndClaveEvento(usuario.getId(), clave)
                .orElseThrow(() -> new IllegalStateException("No se pudo recuperar el aviso del evento " + clave));
        if (insertadas == 0) {
            return null;
        }

        NotificacionDTO creada = aDTO(persistida);
        publicar(usuario.getEmail(), creada);
        return creada;
    }

    private NotificacionDTO guardar(Usuario usuario, TipoNotificacion tipo,
                                    String titulo, String mensaje,
                                    TipoDestinoNotificacion destinoTipo, Integer destinoId,
                                    Integer sucursalId) {
        Notificacion notificacion = new Notificacion();
        notificacion.setUsuario(usuario);
        notificacion.setTipo(tipo);
        notificacion.setTitulo(titulo.trim());
        notificacion.setMensaje(mensaje.trim());
        notificacion.setLeida(false);
        notificacion.setDestinoTipo(destinoTipo);
        notificacion.setDestinoId(destinoId);
        notificacion.setSucursalId(sucursalId != null && sucursalId > 0 ? sucursalId : null);

        NotificacionDTO creada = aDTO(notificacionRepository.save(notificacion));
        publicar(usuario.getEmail(), creada);
        return creada;
    }

    private void publicar(String email, NotificacionDTO notificacion) {
        if (email == null || email.isBlank()) {
            return;
        }
        try {
            RealtimeOutboxEvent event = new RealtimeOutboxEvent();
            event.setRecipient(email.toLowerCase(Locale.ROOT));
            event.setDestination("/queue/notificaciones");
            event.setPayload(objectMapper.writeValueAsString(notificacion));
            outboxRepository.save(event);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("No se pudo serializar la notificación", error);
        }
    }

    private NotificacionDTO aDTO(Notificacion notificacion) {
        return new NotificacionDTO(
                notificacion.getId(),
                notificacion.getTipo(),
                notificacion.getTitulo(),
                notificacion.getMensaje(),
                notificacion.getFechaCreacion(),
                notificacion.isLeida(),
                notificacion.getDestinoTipo(),
                notificacion.getDestinoId(),
                notificacion.getSucursalId());
    }

    private void validar(Usuario usuario, TipoNotificacion tipo, String titulo, String mensaje,
                         TipoDestinoNotificacion destinoTipo, Integer destinoId) {
        if (usuario == null || usuario.getId() == null) {
            throw new BadRequestException("La notificación debe pertenecer a un usuario");
        }
        validarDatos(tipo, titulo, mensaje, destinoTipo, destinoId);
    }

    private void validarDatos(TipoNotificacion tipo, String titulo, String mensaje,
                              TipoDestinoNotificacion destinoTipo, Integer destinoId) {
        if (tipo == null) {
            throw new BadRequestException("El tipo de notificación es obligatorio");
        }
        if (titulo == null || titulo.isBlank()) {
            throw new BadRequestException("El título de la notificación es obligatorio");
        }
        if (titulo.trim().length() > LONGITUD_TITULO) {
            throw new BadRequestException(
                    "El título no puede superar los " + LONGITUD_TITULO + " caracteres");
        }
        if (mensaje == null || mensaje.isBlank()) {
            throw new BadRequestException("El mensaje de la notificación es obligatorio");
        }
        if (mensaje.trim().length() > LONGITUD_MENSAJE) {
            throw new BadRequestException(
                    "El mensaje no puede superar los " + LONGITUD_MENSAJE + " caracteres");
        }
        if (destinoTipo != null && (destinoId == null || destinoId <= 0)) {
            throw new BadRequestException(
                    "El destino de la notificación requiere un identificador válido");
        }
    }

    private int tamanoValido(int tamano) {
        if (tamano <= 0) {
            return TAMANO_DEFECTO;
        }
        return Math.min(tamano, TAMANO_MAXIMO);
    }

    private String emailAutenticado(String email) {
        if (email == null || email.isBlank()) {
            throw new UnauthorizedException("No autenticado");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String emailDestino(String email) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("El email del destinatario es obligatorio");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
