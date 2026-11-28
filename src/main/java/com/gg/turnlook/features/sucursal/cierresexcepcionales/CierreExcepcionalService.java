package com.gg.turnlook.features.sucursal.cierresexcepcionales;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.dto.SucursalCierresExcepcionalesDTO;
import com.gg.turnlook.features.turno.TurnoBajaService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/// Dueño de la configuración de cierres excepcionales de una sucursal.
/// Un cierre nuevo cancela, en la misma transacción, los turnos activos de esa
/// sucursal y fecha mediante el mecanismo existente de bajas.
@Service
@RequiredArgsConstructor
public class CierreExcepcionalService {

    private final SucursalCierreExcepcionalRepository repo;
    private final SucursalService sucursalService;
    private final TurnoBajaService turnoBajaService;

    @Transactional(readOnly = true)
    public SucursalCierresExcepcionalesDTO listar(Integer sucursalId, String empleadorEmail) {
        validarEmpleador(sucursalId, empleadorEmail);
        return new SucursalCierresExcepcionalesDTO(fechasGuardadas(sucursalId));
    }

    /// Guarda el estado completo. Las fechas nuevas cancelan sus turnos
    /// afectados; las fechas que se desmarcan sólo se eliminan (nunca se
    /// restauran turnos cancelados anteriormente).
    @Transactional
    public SucursalCierresExcepcionalesDTO actualizar(Integer sucursalId,
                                                       SucursalCierresExcepcionalesDTO dto,
                                                       String empleadorEmail) {
        validarEmpleador(sucursalId, empleadorEmail);

        if (dto == null || dto.getFechas() == null) {
            throw new BadRequestException("La lista de fechas es obligatoria");
        }

        TreeSet<LocalDate> deseadas = new TreeSet<>();
        for (LocalDate fecha : dto.getFechas()) {
            if (fecha == null) {
                throw new BadRequestException("La fecha no puede ser nula");
            }
            deseadas.add(fecha);
        }

        List<SucursalCierreExcepcional> existentes = repo.findPorSucursal(sucursalId);
        Set<LocalDate> guardadas = existentes.stream()
                .map(SucursalCierreExcepcional::getFecha)
                .collect(Collectors.toSet());

        List<SucursalCierreExcepcional> aBorrar = existentes.stream()
                .filter(c -> !deseadas.contains(c.getFecha()))
                .toList();
        if (!aBorrar.isEmpty()) {
            repo.deleteAll(aBorrar);
        }

        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        List<SucursalCierreExcepcional> aGuardar = new ArrayList<>();
        for (LocalDate fecha : deseadas) {
            if (!guardadas.contains(fecha)) {
                aGuardar.add(new SucursalCierreExcepcional(sucursal, fecha));
            }
        }
        if (!aGuardar.isEmpty()) {
            repo.saveAll(aGuardar);
        }

        // Se cancela después de persistir los cierres, pero dentro de la misma
        // transacción: si falla la cancelación se revierte el cierre guardado.
        for (LocalDate fecha : new LinkedHashSet<>(deseadas)) {
            if (!guardadas.contains(fecha)) {
                turnoBajaService.cancelarPorCierreExcepcional(sucursalId, fecha);
            }
        }

        return new SucursalCierresExcepcionalesDTO(new ArrayList<>(deseadas));
    }

    /// Consultas de disponibilidad: una sola lectura para todo el rango.
    @Transactional(readOnly = true)
    public boolean estaCerrado(Integer sucursalId, LocalDate fecha) {
        return sucursalId != null && fecha != null && repo.existsPorSucursalYFecha(sucursalId, fecha);
    }

    @Transactional(readOnly = true)
    public Set<LocalDate> fechasCerradas(Integer sucursalId, LocalDate desde, LocalDate hasta) {
        if (sucursalId == null || desde == null || hasta == null || desde.isAfter(hasta)) {
            return Set.of();
        }
        return repo.findFechasCerradas(sucursalId, desde, hasta);
    }

    private List<LocalDate> fechasGuardadas(Integer sucursalId) {
        return repo.findPorSucursal(sucursalId).stream()
                .map(SucursalCierreExcepcional::getFecha)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }

    private void validarEmpleador(Integer sucursalId, String empleadorEmail) {
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        if (!sucursalService.esEmpleadorAca(sucursal, Objects.requireNonNullElse(empleadorEmail, ""))) {
            throw new ForbiddenException("No tenes permisos");
        }
    }
}
