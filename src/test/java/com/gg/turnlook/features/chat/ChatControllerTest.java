package com.gg.turnlook.features.chat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gg.turnlook.features.chat.dto.AccesoChatTurnoDTO;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Contrato HTTP del acceso al chat desde el detalle de un turno (SCRUM-334). */
class ChatControllerTest {

    private ChatService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(ChatService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ChatController(service))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("cliente@example.com", null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void exponeLaConversacionDelTurnoParaUnaDeLasPartes() throws Exception {
        when(service.accesoDesdeTurno(100, "cliente@example.com"))
                .thenReturn(new AccesoChatTurnoDTO(50, true, true, 2L, "Empleado Uno", "CLIENTE"));

        mockMvc.perform(get("/conversaciones/turno/100/acceso"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeAcceder").value(true))
                .andExpect(jsonPath("$.conversacionId").value(50))
                .andExpect(jsonPath("$.mensajesNoLeidos").value(2))
                .andExpect(jsonPath("$.interlocutor").value("Empleado Uno"))
                .andExpect(jsonPath("$.rol").value("CLIENTE"));

        verify(service).accesoDesdeTurno(100, "cliente@example.com");
    }

    @Test
    void noFiltraLaConversacionAUnUsuarioSinRelacion() throws Exception {
        when(service.accesoDesdeTurno(100, "cliente@example.com"))
                .thenReturn(new AccesoChatTurnoDTO(null, false, false, 0L, null, null));

        mockMvc.perform(get("/conversaciones/turno/100/acceso"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeAcceder").value(false))
                .andExpect(jsonPath("$.conversacionId").doesNotExist())
                .andExpect(jsonPath("$.mensajesNoLeidos").value(0));
    }
}
