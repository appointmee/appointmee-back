package com.gg.turnlook.features.estadisticas;

import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.usuario.rol.ERol;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.Value;

/** Respuesta de gráficos: series temporales y métricas no disponibles. */
@Value
public class EstadisticasResponseDTO {
    /** Rango solicitado. */
    LocalDate desde;
    /** Rango solicitado. */
    LocalDate hasta;
    /** Granularidad aplicada: DIA, SEMANA o MES. */
    String agrupacion;
    /** Cantidad de turnos por estado en cada periodo. */
    List<TurnosPeriodo> turnosPorPeriodo;
    /** Cantidad de turnos por servicio en el rango. */
    List<DemandaServicio> demandaPorServicio;
    /** Cancelaciones sobre turnos concluidos (REALIZADO o CANCELADO). */
    Cancelaciones cancelaciones;
    /** Ocupación: marcada como no disponible por falta de jornadas históricas. */
    DatoNoDisponible ocupacion;
    /** Ingresos: marcado como no disponible porque no se persisten pagos. */
    DatoNoDisponible ingresos;
    /** Ausencias: marcado como no disponible por no existir ese estado. */
    DatoNoDisponible ausencias;

    /** @param periodo clave del periodo, @param estados conteo por EstadoTurno. */
    public record TurnosPeriodo(String periodo, Map<EstadoTurno, Long> estados) {}
    /** @param cantidad cantidad de turnos del servicio en el rango. */
    public record DemandaServicio(Integer servicioId, String servicio, long cantidad) {}
    /** @param tasa porcentaje de cancelación sobre turnos concluidos. */
    public record Cancelaciones(long cantidad, long turnosConcluidos, BigDecimal tasa,
                                List<CancelacionesPeriodo> porPeriodo) {}
    /** @param tasa porcentaje de cancelación dentro de ese periodo. */
    public record CancelacionesPeriodo(String periodo, long cancelados,
                                       long turnosConcluidos, BigDecimal tasa) {}
    /** @param disponible false cuando la métrica no puede calcularse; @param motivo explicación. */
    public record DatoNoDisponible(boolean disponible, String motivo) {}

    /** Respuesta global para el panel de administración. */
    public record Admin(LocalDate desde, LocalDate hasta, String agrupacion,
                        List<AdminTurnosPeriodo> turnosPorPeriodo,
                        Usuarios usuarios, Sucursales sucursales) {}

    /** Conteo de turnos globales por estado y periodo. */
    public record AdminTurnosPeriodo(String periodo, Map<EstadoTurno, Long> estados) {}
    /** Altas por periodo y usuarios activos actualmente por rol. */
    public record Usuarios(List<UsuariosPeriodo> nuevosPorPeriodo,
                           Map<ERol, Long> activosActualesPorRol) {}
    /** Altas de usuarios de un periodo, desglosadas por rol. */
    public record UsuariosPeriodo(String periodo, Map<ERol, Long> altasPorRol) {}
    /** Altas de sucursales por periodo y estado actual. */
    public record Sucursales(List<SucursalesPeriodo> nuevasPorPeriodo,
                             long activasActualmente, long inactivasActualmente) {}
    /** @param nuevas cantidad de sucursales creadas en el periodo. */
    public record SucursalesPeriodo(String periodo, long nuevas) {}
}
