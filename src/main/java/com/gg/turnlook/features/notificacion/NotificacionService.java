package com.gg.turnlook.features.notificacion;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.common.exception.UnauthorizedException;
import com.gg.turnlook.features.notificacion.dto.ContadorNoLeidasDTO;
import com.gg.turnlook.features.notificacion.dto.NotificacionDTO;
import com.gg.turnlook.features.notificacion.dto.PaginaNotificacionesDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Reglas de negocio de las notificaciones in-app.
 *
 * <p>Las lecturas se hacen siempre con el email del usuario autenticado.
 * La creación es interna: la invocan los módulos que generan eventos
 * (turnos, pagos, etc.), nunca el cliente a través de un endpoint público.</p>
 */
@Service
@RequiredArgsConstructor
public class NotificacionService {

    /** Tamaño de página cuando el parámetro del cliente no es válido. */
    public static final int TAMANO_DEFECTO = 20;
    /** Tope de tamaño de página, aunque el cliente solicite más. */
    public static final int TAMANO_MAXIMO = 50;

    // Límites de texto: deben coincidir con las longitudes de las columnas de la entidad.
    private static final int LONGITUD_TITULO = 120;
    private static final int LONGITUD_MENSAJE = 500;

    private final NotificacionRepository notificacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Devuelve una página de notificaciones propias filtrada sólo por estado.
     *
     * @param email email del principal autenticado
     * @param leida filtro de lectura; {@code null} no filtra
     * @param pagina número de página, negativo se interpreta como cero
     * @param tamano tamaño solicitado, normalizado por {@link #tamanoValido(int)}
     * @return página con el contador de no leídas del usuario
     */
    public PaginaNotificacionesDTO listar(String email, Boolean leida, int pagina, int tamano) {
        return listar(email, null, leida, pagina, tamano);
    }

    /**
     * Devuelve una página de notificaciones propias. Los filtros por tipo y por
     * estado se combinan: {@code null} en cualquiera significa "sin filtro".
     *
     * @param email email del principal autenticado
     * @param tipo filtro de categoría; {@code null} no filtra
     * @param leida filtro de lectura; {@code null} no filtra
     * @param pagina número de página, negativo se interpreta como cero
     * @param tamano tamaño solicitado, normalizado por {@link #tamanoValido(int)}
     * @return página con el contador de no leídas del usuario
     */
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

    /**
     * Marca como leída una notificación propia. Es idempotente: marcar dos veces
     * la misma notificación no es un error. Una notificación de otra cuenta se
     * reporta como no encontrada para no revelar su existencia.
     *
     * @param email email del principal autenticado
     * @param id identificador de la notificación propia
     * @return contador de no leídas actualizado
     */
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

    /**
     * Marca como leídas todas las notificaciones propias, opcionalmente de un tipo.
     *
     * @param email email del principal autenticado
     * @param tipo filtro de categoría; {@code null} incluye todas
     * @return contador de no leídas actualizado
     */
    @Transactional
    public ContadorNoLeidasDTO marcarTodasLeidas(String email, TipoNotificacion tipo) {
        String autenticado = emailAutenticado(email);
        notificacionRepository.marcarTodasLeidas(autenticado, tipo);
        return new ContadorNoLeidasDTO(notificacionRepository.contarNoLeidas(autenticado));
    }

    /**
     * Marca como leídas las notificaciones de mensajes de una conversación y devuelve
     * el contador actualizado. Es el puente entre la marca de lectura del chat y el
     * centro de notificaciones (US-CHAT-05 / US-NOT-04).
     *
     * @param email email del principal autenticado
     * @param conversacionId conversación que el usuario acaba de abrir
     * @return contador de no leídas actualizado
     */
    @Transactional
    public ContadorNoLeidasDTO marcarLeidasDeConversacion(String email, Integer conversacionId) {
        String autenticado = emailAutenticado(email);
        if (conversacionId == null || conversacionId <= 0) {
            throw new BadRequestException("El identificador de la conversación no es válido");
        }
        notificacionRepository.marcarLeidasDeConversacion(
                autenticado, TipoNotificacion.MENSAJE,
                TipoDestinoNotificacion.CONVERSACION, conversacionId);
        return new ContadorNoLeidasDTO(notificacionRepository.contarNoLeidas(autenticado));
    }

    /**
     * Contador de no leídas del usuario autenticado, calculado en la base.
     *
     * @param email email del principal autenticado
     * @return cantidad de notificaciones propias sin leer
     */
    @Transactional(readOnly = true)
    public ContadorNoLeidasDTO contarNoLeidas(String email) {
        return new ContadorNoLeidasDTO(
                notificacionRepository.contarNoLeidas(emailAutenticado(email)));
    }

    /**
     * Crea una notificación buscando al destinatario por email (uso interno).
     *
     * @param email email del destinatario; se normaliza a minúsculas
     * @param tipo categoría de la notificación
     * @param titulo texto breve de la notificación
     * @param mensaje texto descriptivo de la notificación
     * @return notificación creada y difundida al canal del usuario
     */
    @Transactional
    public NotificacionDTO registrar(String email, TipoNotificacion tipo,
                                     String titulo, String mensaje) {
        return registrar(email, tipo, titulo, mensaje, null, null, null);
    }

    /**
     * Crea una notificación con destino concreto buscando al destinatario por email.
     *
     * @param email email del destinatario activo
     * @param tipo categoría de la notificación
     * @param titulo texto breve de la notificación
     * @param mensaje texto descriptivo de la notificación
     * @param destinoTipo entidad a abrir; {@code null} si no hay navegación asociada
     * @param destinoId id de esa entidad, obligatorio si hay destinoTipo
     * @param sucursalId sucursal necesaria para armar la ruta, si corresponde
     * @return notificación creada y difundida al canal del usuario
     */
    @Transactional
    public NotificacionDTO registrar(String email, TipoNotificacion tipo,
                                     String titulo, String mensaje,
                                     TipoDestinoNotificacion destinoTipo, Integer destinoId,
                                     Integer sucursalId) {
        String destinatario = emailDestino(email);
        Usuario usuario = usuarioRepository.findByEmailAndActivoTrue(destinatario)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        return registrar(usuario, tipo, titulo, mensaje, destinoTipo, destinoId, sucursalId);
    }

    /**
     * Crea una notificación para un usuario ya resuelto (uso interno).
     *
     * @param usuario destinatario persistido
     * @param tipo categoría de la notificación
     * @param titulo texto breve de la notificación
     * @param mensaje texto descriptivo de la notificación
     * @return notificación creada y difundida al canal del usuario
     */
    @Transactional
    public NotificacionDTO registrar(Usuario usuario, TipoNotificacion tipo,
                                     String titulo, String mensaje) {
        return registrar(usuario, tipo, titulo, mensaje, null, null, null);
    }

    /**
     * Crea una notificación para un usuario ya resuelto con destino concreto.
     *
     * <p>Se ejecuta en su propia transacción: la generación ante eventos es secundaria
     * y un fallo aquí no debe marcar como rollback-only la operación de negocio que la
     * disparó (por ejemplo, un webhook de pago o el envío de un mensaje).</p>
     *
     * @param usuario destinatario persistido
     * @param tipo categoría de la notificación
     * @param titulo texto breve de la notificación
     * @param mensaje texto descriptivo de la notificación
     * @param destinoTipo entidad a abrir; {@code null} si no hay navegación asociada
     * @param destinoId id de esa entidad, obligatorio si hay destinoTipo
     * @param sucursalId sucursal necesaria para armar la ruta, si corresponde
     * @return notificación creada y difundida al canal del usuario
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificacionDTO registrar(Usuario usuario, TipoNotificacion tipo,
                                     String titulo, String mensaje,
                                     TipoDestinoNotificacion destinoTipo, Integer destinoId,
                                     Integer sucursalId) {
        validar(usuario, tipo, titulo, mensaje, destinoTipo, destinoId);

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

    /**
     * Difunde la notificación recién creada por STOMP al canal privado del usuario.
     * Si hay transacción activa, espera al commit para no avisar de un cambio que
     * después se revierte. El broker resuelve el canal por el Principal autenticado,
     * sin exponer el email en el destino STOMP.
     *
     * @param email email del destinatario
     * @param notificacion notificación recién creada
     */
    private void publicar(String email, NotificacionDTO notificacion) {
        if (email == null || email.isBlank()) {
            return;
        }
        Runnable envio = () -> messagingTemplate.convertAndSendToUser(
                email.toLowerCase(Locale.ROOT),
                "/queue/notificaciones",
                notificacion);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            envio.run();
                        }
                    });
        } else {
            envio.run();
        }
    }

    /**
     * Convierte la entidad a DTO, evitando exponer la relación con el usuario dueño.
     *
     * @param notificacion entidad persistida
     * @return representación pública con destino y contador de lectura
     */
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

    /**
     * Valida los datos obligatorios y las longitudes antes de persistir. La coherencia
     * destinoTipo/destinoId se comprueba aquí para no guardar notificaciones no navegables.
     *
     * @param usuario destinatario, debe estar persistido
     * @param tipo categoría obligatoria
     * @param titulo texto obligatorio, de hasta 120 caracteres
     * @param mensaje texto obligatorio, de hasta 500 caracteres
     * @param destinoTipo entidad a abrir, opcional
     * @param destinoId id de la entidad, obligatorio si hay destinoTipo
     */
    private void validar(Usuario usuario, TipoNotificacion tipo, String titulo, String mensaje,
                         TipoDestinoNotificacion destinoTipo, Integer destinoId) {
        if (usuario == null || usuario.getId() == null) {
            throw new BadRequestException("La notificación debe pertenecer a un usuario");
        }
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

    /**
     * Normaliza el tamaño de página: valores no positivos usan el defecto y los excesivos
     * se recortan al máximo permitido.
     *
     * @param tamano tamaño solicitado por el cliente
     * @return tamaño efectivo de la página
     */
    private int tamanoValido(int tamano) {
        if (tamano <= 0) {
            return TAMANO_DEFECTO;
        }
        return Math.min(tamano, TAMANO_MAXIMO);
    }

    /**
     * Valida y normaliza el email del principal; las lecturas siempre quedan acotadas
     * al usuario autenticado.
     *
     * @param email email recibido del principal JWT
     * @return email normalizado
     */
    private String emailAutenticado(String email) {
        if (email == null || email.isBlank()) {
            throw new UnauthorizedException("No autenticado");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Valida y normaliza el email del destinatario interno, distinto del autenticado.
     *
     * @param email email del usuario al que se va a notificar
     * @return email normalizado
     */
    private String emailDestino(String email) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("El email del destinatario es obligatorio");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
