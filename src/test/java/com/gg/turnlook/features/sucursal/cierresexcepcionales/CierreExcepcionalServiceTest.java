package com.gg.turnlook.features.sucursal.cierresexcepcionales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.dto.SucursalCierresExcepcionalesDTO;
import com.gg.turnlook.features.turno.TurnoBajaService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** SCRUM-375: configuración de cierres y cancelación de los turnos afectados. */
class CierreExcepcionalServiceTest {

    private SucursalCierreExcepcionalRepository repo;
    private SucursalService sucursalService;
    private TurnoBajaService turnoBajaService;
    private CierreExcepcionalService service;
    private Sucursal sucursal;

    private final LocalDate dia1 = LocalDate.of(2026, 12, 1);
    private final LocalDate dia2 = LocalDate.of(2026, 12, 2);
    private final LocalDate dia3 = LocalDate.of(2026, 12, 3);

    @BeforeEach
    void setUp() {
        repo = mock(SucursalCierreExcepcionalRepository.class);
        sucursalService = mock(SucursalService.class);
        turnoBajaService = mock(TurnoBajaService.class);
        service = new CierreExcepcionalService(repo, sucursalService, turnoBajaService);

        sucursal = new Sucursal();
        sucursal.setId(10);
        when(sucursalService.listarSucursalPorId(10)).thenReturn(sucursal);
        when(sucursalService.esEmpleadorAca(sucursal, "dueno@test.com")).thenReturn(true);
    }

    @Test
    void listarDevuelveLasFechasGuardadasOrdenadas() {
        when(repo.findPorSucursal(10)).thenReturn(List.of(
                cierre(dia3), cierre(dia1), cierre(dia2)));

        SucursalCierresExcepcionalesDTO dto = service.listar(10, "dueno@test.com");

        assertEquals(List.of(dia1, dia2, dia3), dto.getFechas());
    }

    @Test
    void unEmpleadorAjenoNoPuedeLeerNiModificarLosCierres() {
        assertThrows(ForbiddenException.class, () -> service.listar(10, "otro@test.com"));
        assertThrows(ForbiddenException.class,
                () -> service.actualizar(10, new SucursalCierresExcepcionalesDTO(List.of()),
                        "otro@test.com"));
        verify(repo, never()).saveAll(any());
        verify(turnoBajaService, never()).cancelarPorCierreExcepcional(eq(10), any());
    }

    @Test
    void guardarSoloLasFechasNuevasCancelaSusTurnosYQuitaLasDesmarcadas() {
        when(repo.findPorSucursal(10)).thenReturn(List.of(cierre(dia1), cierre(dia3)));

        SucursalCierresExcepcionalesDTO dto = service.actualizar(10,
                new SucursalCierresExcepcionalesDTO(List.of(dia2, dia1, dia1)),
                "dueno@test.com");

        assertEquals(List.of(dia1, dia2), dto.getFechas());
        verify(repo).deleteAll(anyCollection());
        verify(repo).saveAll(argThat((Iterable<SucursalCierreExcepcional> guardados) -> {
            List<SucursalCierreExcepcional> lista = new ArrayList<>();
            guardados.forEach(lista::add);
            return lista.size() == 1 && dia2.equals(lista.getFirst().getFecha());
        }));
        verify(turnoBajaService).cancelarPorCierreExcepcional(10, dia2);
        verify(turnoBajaService, never()).cancelarPorCierreExcepcional(10, dia1);
        verify(turnoBajaService, never()).cancelarPorCierreExcepcional(10, dia3);
    }

    @Test
    void guardarUnaFechaNuevaLaPersisteYCancelaSoloEsaFecha() {
        when(repo.findPorSucursal(10)).thenReturn(List.of(cierre(dia1)));

        service.actualizar(10,
                new SucursalCierresExcepcionalesDTO(List.of(dia1, dia2)), "dueno@test.com");

        verify(repo).saveAll(anyCollection());
        verify(turnoBajaService).cancelarPorCierreExcepcional(10, dia2);
        verify(turnoBajaService, never()).cancelarPorCierreExcepcional(10, dia1);
    }

    @Test
    void vacarLosCierresEliminaTodosSinRestaurarNiCancelarTurnos() {
        when(repo.findPorSucursal(10)).thenReturn(List.of(cierre(dia1), cierre(dia2)));

        SucursalCierresExcepcionalesDTO dto = service.actualizar(10,
                new SucursalCierresExcepcionalesDTO(List.of()), "dueno@test.com");

        assertEquals(List.of(), dto.getFechas());
        verify(repo).deleteAll(anyCollection());
        verify(repo, never()).saveAll(anyCollection());
        verify(turnoBajaService, never()).cancelarPorCierreExcepcional(eq(10), any());
    }

    @Test
    void unaFechaNulaSeRechazaSinModificarNada() {
        SucursalCierresExcepcionalesDTO dto = new SucursalCierresExcepcionalesDTO();
        dto.setFechas(new ArrayList<>());
        dto.getFechas().add(null);

        assertThrows(BadRequestException.class,
                () -> service.actualizar(10, dto, "dueno@test.com"));
        verify(repo, never()).saveAll(anyCollection());
        verify(turnoBajaService, never()).cancelarPorCierreExcepcional(eq(10), any());
    }

    private SucursalCierreExcepcional cierre(LocalDate fecha) {
        return new SucursalCierreExcepcional(10, sucursal, fecha);
    }
}
