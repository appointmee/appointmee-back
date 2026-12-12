package com.gg.turnlook.features.chat.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.auth.jwt.JwtService;
import com.gg.turnlook.features.chat.ChatAccesoService;
import com.gg.turnlook.features.chat.MensajeService;
import com.gg.turnlook.features.chat.dto.MensajeCrearDTO;
import com.gg.turnlook.features.chat.dto.MensajeResponseDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import io.jsonwebtoken.Claims;
import java.security.Principal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.messaging.support.GenericMessage;
import org.springframework.messaging.support.ImmutableMessageChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.messaging.StompSubProtocolHandler;

class ChatWebSocketTest {

    private final JwtService jwtService = mock(JwtService.class);
    private final UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
    private final ChatAccesoService acceso = mock(ChatAccesoService.class);
    private final MensajeService mensajeService = mock(MensajeService.class);
    private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
    private final MessageChannel canal = mock(MessageChannel.class);

    private JwtChannelInterceptor interceptor;
    private ChatWebSocketController controller;
    private final Principal principal = () -> "cliente@example.com";

    @BeforeEach
    void setUp() {
        interceptor = new JwtChannelInterceptor(jwtService, usuarioRepo, acceso);
        controller = new ChatWebSocketController(mensajeService, messagingTemplate);
    }

    private Message<byte[]> mensaje(StompHeaderAccessor accessor) {
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private StompHeaderAccessor conectado() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        accessor.setDestination("/app/conversaciones/50/mensajes");
        accessor.setUser(new UsernamePasswordAuthenticationToken("cliente@example.com", null, List.of()));
        return accessor;
    }

    private void jwtValido() {
        Claims claims = mock(Claims.class);
        when(jwtService.validarAccessToken("token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("cliente@example.com");
        when(claims.get("id", Integer.class)).thenReturn(1);
        when(claims.get("version", Integer.class)).thenReturn(0);

        Usuario usuario = mock(Usuario.class);
        when(usuario.getId()).thenReturn(1);
        when(usuario.isEmailVerificado()).thenReturn(true);
        when(usuario.getCredencialesVersion()).thenReturn(0);
        when(usuarioRepo.findByEmailAndActivoTrue("cliente@example.com"))
                .thenReturn(Optional.of(usuario));
    }

    @Test
    void connectConJwtValidoAsignaUsuarioYSesion() {
        jwtValido();
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer token");
        Map<String, Object> atributos = new HashMap<>();
        accessor.setSessionAttributes(atributos);

        Message<?> resultado = interceptor.preSend(mensaje(accessor), canal);

        assertNotNull(resultado);
        StompHeaderAccessor salida = StompHeaderAccessor.wrap(resultado);
        assertEquals("cliente@example.com", salida.getUser().getName());
        assertSame(atributos, salida.getSessionAttributes());
        assertEquals("cliente@example.com", atributos.get(JwtChannelInterceptor.ATRIBUTO_EMAIL));
    }

    @Test
    void conservaIdentidadEntreFramesDeLaMismaSesionStomp() throws Exception {
        jwtValido();
        when(acceso.esParticipante(50, "cliente@example.com")).thenReturn(true);

        WebSocketSession sesion = mock(WebSocketSession.class);
        when(sesion.getId()).thenReturn("sesion-chat");
        when(sesion.getAttributes()).thenReturn(new HashMap<>());
        List<String> respuestas = new ArrayList<>();
        doAnswer(invocacion -> {
            TextMessage respuesta = invocacion.getArgument(0);
            respuestas.add(respuesta.getPayload());
            return null;
        }).when(sesion).sendMessage(any(TextMessage.class));

        StompSubProtocolHandler protocolo = new StompSubProtocolHandler();
        ExecutorSubscribableChannel entrada = new ExecutorSubscribableChannel();
        entrada.addInterceptor(interceptor);
        // Spring registra este interceptor después de los interceptores de la aplicación.
        entrada.addInterceptor(new ImmutableMessageChannelInterceptor());
        protocolo.afterSessionStarted(sesion, entrada);
        List<StompHeaderAccessor> recibidos = new ArrayList<>();
        entrada.subscribe(mensaje -> recibidos.add(StompHeaderAccessor.wrap(mensaje)));

        ExecutorSubscribableChannel salida = new ExecutorSubscribableChannel();
        salida.subscribe(mensaje -> protocolo.handleMessageToClient(sesion, mensaje));
        SimpleBrokerMessageHandler broker = new SimpleBrokerMessageHandler(
                entrada, salida, new ExecutorSubscribableChannel(), List.of("/topic", "/queue"));
        broker.start();
        try {
            protocolo.handleMessageFromClient(sesion, new TextMessage(
                    "CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer token\n\n\0"), entrada);
            assertTrue(respuestas.stream().anyMatch(respuesta -> respuesta.startsWith("CONNECTED\n")),
                    () -> "No se recibió CONNECTED: " + respuestas);

            protocolo.handleMessageFromClient(sesion, new TextMessage(
                    "SUBSCRIBE\nid:chat\ndestination:/topic/conversaciones/50\n\n\0"), entrada);
            protocolo.handleMessageFromClient(sesion, new TextMessage(
                    "SEND\ndestination:/app/conversaciones/50/mensajes\n\n{}\0"), entrada);
            protocolo.handleMessageFromClient(sesion, new TextMessage(
                    "SUBSCRIBE\nid:notificaciones\ndestination:/user/queue/notificaciones\n\n\0"), entrada);

            assertEquals(List.of(StompCommand.CONNECT, StompCommand.SUBSCRIBE, StompCommand.SEND,
                    StompCommand.SUBSCRIBE), recibidos.stream().map(StompHeaderAccessor::getCommand).toList());
            assertEquals(List.of("/topic/conversaciones/50", "/app/conversaciones/50/mensajes",
                    "/user/queue/notificaciones"), recibidos.subList(1, 4).stream()
                    .map(StompHeaderAccessor::getDestination).toList());
            for (StompHeaderAccessor frame : recibidos) {
                assertEquals(sesion.getId(), frame.getSessionId());
                assertEquals("cliente@example.com", frame.getUser().getName());
            }
            assertEquals("cliente@example.com", sesion.getAttributes().get(JwtChannelInterceptor.ATRIBUTO_EMAIL));
            verify(sesion, never()).close(any(CloseStatus.class));

            protocolo.handleMessageFromClient(sesion, new TextMessage(
                    "SUBSCRIBE\nid:ajeno\ndestination:/topic/conversaciones/51\n\n\0"), entrada);

            verify(acceso).esParticipante(51, "cliente@example.com");
            assertEquals(4, recibidos.size());
            assertTrue(respuestas.stream().anyMatch(respuesta -> respuesta.startsWith("ERROR\n")),
                    () -> "No se recibió ERROR: " + respuestas);
            verify(sesion).close(CloseStatus.PROTOCOL_ERROR);
        } finally {
            broker.stop();
        }
    }

    @Test
    void connectSinTokenSeRechaza() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);

        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(mensaje(accessor), canal));
    }

    @ParameterizedTest
    @EnumSource(value = StompCommand.class, names = {"CONNECT", "SUBSCRIBE", "SEND"})
    void rechazaFramesProtegidosSinAccessorOriginal(StompCommand comando) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(comando);
        Message<byte[]> frame = new GenericMessage<>(new byte[0], accessor.toMap());

        AccessDeniedException error = assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(frame, canal));
        assertEquals("No se pudo recuperar el contexto STOMP", error.getMessage());
    }

    @Test
    void sendSinAutenticarSeRechaza() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        accessor.setDestination("/app/conversaciones/50/mensajes");

        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(mensaje(accessor), canal));
    }

    @Test
    void sendDeNoParticipanteSeRechaza() {
        when(acceso.esParticipante(50, "cliente@example.com")).thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(mensaje(conectado()), canal));
    }

    @Test
    void subscribeDeParticipantePasa() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/conversaciones/50");
        accessor.setUser(new UsernamePasswordAuthenticationToken("cliente@example.com", null, List.of()));
        when(acceso.esParticipante(50, "cliente@example.com")).thenReturn(true);

        assertNotNull(interceptor.preSend(mensaje(accessor), canal));
    }

    @Test
    void subscribeAlCanalPrivadoDeNotificacionesPasa() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/user/queue/notificaciones");
        accessor.setUser(new UsernamePasswordAuthenticationToken("cliente@example.com", null, List.of()));

        assertNotNull(interceptor.preSend(mensaje(accessor), canal));
    }

    @Test
    void noSePuedeUsarUnDestinoDeNotificacionesConEmail() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/notificaciones/otro@example.com");
        accessor.setUser(new UsernamePasswordAuthenticationToken("cliente@example.com", null, List.of()));

        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(mensaje(accessor), canal));
    }

    @Test
    void enviarPersisteYReemiteAlTopic() {
        MensajeCrearDTO dto = new MensajeCrearDTO("hola", UUID.randomUUID());
        MensajeResponseDTO esperado = new MensajeResponseDTO(
                7L, 50, 1, "Cliente Uno", "hola", null, null, dto.getClienteMensajeId());
        when(mensajeService.enviar(50, dto, "cliente@example.com")).thenReturn(esperado);

        controller.enviar(50, dto, principal);

        verify(mensajeService).enviar(50, dto, "cliente@example.com");
        verify(messagingTemplate).convertAndSend("/topic/conversaciones/50", esperado);
    }

    @Test
    void ackReemiteElEstadoActualizado() {
        MensajeResponseDTO esperado = new MensajeResponseDTO(
                7L, 50, 4, "Empleado Cuatro", "hola", null, null, UUID.randomUUID());
        when(mensajeService.marcarEntregado(50, 7L, "cliente@example.com")).thenReturn(esperado);

        controller.entregado(50, 7L, principal);

        verify(mensajeService).marcarEntregado(50, 7L, "cliente@example.com");
        verify(messagingTemplate).convertAndSend("/topic/conversaciones/50", esperado);
        verify(messagingTemplate, never()).convertAndSend("/topic/conversaciones/51", esperado);
    }
}
