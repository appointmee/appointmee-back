package com.gg.turnlook.features.sucursal.diaslaborables;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.util.DiasSemanaUtil;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.diaslaborables.dto.EmpleadoDiasLaborablesActualizarDTO;
import com.gg.turnlook.features.sucursal.diaslaborables.dto.EmpleadoDiasLaborablesDTO;
import com.gg.turnlook.features.sucursal.diaslaborables.dto.SucursalDiasLaborablesActualizarDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Único lugar con la regla de negocio de días laborables. La configuración se
 * guarda por {@code (sucursal, empleado)} y solo afecta a reservas futuras:
 * ningún método de esta clase consulta ni modifica turnos. La disponibilidad de
 * una fecha también exige que la sucursal abra ese día y que no exista un cierre
 * excepcional, pero esas dos comprobaciones viven en sus propios servicios.
 */
@Service
public class EmpleadoDiasLaborablesService {

    private final EmpleadoDiasLaborablesRepository repo;
    private final SucursalService sucursalService;
    private final UsuarioRepository usuarioRepo;

    /**
     * @param repo repositorio de la configuración por clave compuesta
     * @param sucursalService carga de la sucursal y validación de empleador
     * @param usuarioRepo resolución de los empleados activos de la sucursal
     */
    public EmpleadoDiasLaborablesService(EmpleadoDiasLaborablesRepository repo,
                                         SucursalService sucursalService,
                                         UsuarioRepository usuarioRepo) {
        this.repo = repo;
        this.sucursalService = sucursalService;
        this.usuarioRepo = usuarioRepo;
    }

    /**
     * Días laborables de todos los empleados activos de una sucursal. Quienes
     * no tienen fila configurada figuran con la lista vacía.
     *
     * @param sucursalId sucursal consultada
     * @param empleadorEmail email del principal autenticado
     * @return configuración por empleado
     * @throws ForbiddenException si el usuario no administra la sucursal
     */
    @Transactional(readOnly = true)
    public List<EmpleadoDiasLaborablesDTO> listarPorSucursal(Integer sucursalId,
                                                             String empleadorEmail) {
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        validarEmpleador(sucursal, empleadorEmail);

        List<Usuario> empleados = usuarioRepo.findActivosBySucursalId(sucursalId);

        Map<Integer, Set<DayOfWeek>> diasPorEmpleado =
                diasPorEmpleado(sucursalId, empleados.stream().map(Usuario::getId).toList());

        return empleados.stream()
                .map(empleado -> new EmpleadoDiasLaborablesDTO(
                        empleado.getId(),
                        DiasSemanaUtil.aNombresLaborables(
                                diasPorEmpleado.get(empleado.getId()))))
                .toList();
    }

    /**
     * Estado final deseado de varios empleados en una sola transacción. Los
     * días ausentes quedan desactivados y los empleados no incluidos no se
     * tocan. Cada día enviado debe ser también día de apertura de la sucursal y
     * no puede solaparse con otra sucursal donde el empleado siga vinculado.
     *
     * @param sucursalId sucursal a configurar
     * @param dto cambios por empleado; una lista vacía de días borra la fila
     * @param empleadorEmail email del principal autenticado
     * @throws BadRequestException si faltan ids, se repite un empleado, el día no
     *                             es de apertura o no hay cambios
     * @throws ConflictException si el empleado no pertenece a la sucursal o ya
     *                           trabaja ese día en otra
     * @throws ForbiddenException si el usuario no administra la sucursal
     */
    @Transactional
    public void actualizar(Integer sucursalId,
                           SucursalDiasLaborablesActualizarDTO dto,
                           String empleadorEmail) {
        Sucursal sucursal = sucursalService.listarSucursalPorId(sucursalId);
        validarEmpleador(sucursal, empleadorEmail);

        if (dto == null || dto.getCambios() == null) {
            throw new BadRequestException("La lista de cambios es obligatoria");
        }

        List<EmpleadoDiasLaborablesActualizarDTO> cambios = dto.getCambios();
        if (cambios.isEmpty()) return;

        Set<Integer> idsSolicitados = new LinkedHashSet<>();
        for (EmpleadoDiasLaborablesActualizarDTO cambio : cambios) {
            if (cambio == null || cambio.getEmpleadoId() == null) {
                throw new BadRequestException("El identificador del empleado es obligatorio");
            }
            if (!idsSolicitados.add(cambio.getEmpleadoId())) {
                throw new BadRequestException("El empleado aparece mas de una vez en los cambios");
            }
        }

        Map<Integer, Usuario> empleadosSucursal =
                usuarioRepo.findActivosBySucursalId(sucursalId).stream()
                        .collect(Collectors.toMap(Usuario::getId, Function.identity(), (a, b) -> a));

        Map<Integer, Set<DayOfWeek>> diasFinales = new LinkedHashMap<>();
        for (EmpleadoDiasLaborablesActualizarDTO cambio : cambios) {
            if (!empleadosSucursal.containsKey(cambio.getEmpleadoId())) {
                throw new ConflictException("El empleado no pertenece a la sucursal");
            }

            Set<DayOfWeek> dias = DiasSemanaUtil.aDiasLaborables(cambio.getDiasLaborables());
            for (DayOfWeek dia : dias) {
                if (!sucursal.abreElDia(dia)) {
                    throw new BadRequestException("El dia " + dia.name()
                            + " no es un dia de apertura de la sucursal");
                }
            }
            diasFinales.put(cambio.getEmpleadoId(), dias);
        }

        validarSinSolapamientoEntreSucursales(sucursalId, idsSolicitados, diasFinales);

        Map<Integer, EmpleadoDiasLaborables> existentes =
                repo.findPorSucursalYEmpleados(sucursalId, idsSolicitados).stream()
                        .collect(Collectors.toMap(
                                c -> c.getId().getEmpleadoId(), Function.identity(), (a, b) -> a));

        List<EmpleadoDiasLaborables> aGuardar = new ArrayList<>();
        List<EmpleadoDiasLaborables> aBorrar = new ArrayList<>();

        for (Map.Entry<Integer, Set<DayOfWeek>> entry : diasFinales.entrySet()) {
            Integer empleadoId = entry.getKey();
            Set<DayOfWeek> dias = entry.getValue();
            EmpleadoDiasLaborables actual = existentes.get(empleadoId);

            if (dias.isEmpty()) {
                if (actual != null) aBorrar.add(actual);
                continue;
            }

            if (actual == null) {
                actual = new EmpleadoDiasLaborables(
                        new EmpleadoDiasLaborablesId(sucursalId, empleadoId), new HashSet<>());
            }
            actual.setDias(new HashSet<>(dias));
            aGuardar.add(actual);
        }

        if (!aBorrar.isEmpty()) repo.deleteAllInBatch(aBorrar);
        if (!aGuardar.isEmpty()) repo.saveAll(aGuardar);
    }

    /**
     * Días laborables de un empleado en una sucursal. Sin configuración = sin
     * días laborables, tanto para un empleado nuevo como para recién dado de
     * alta en la sucursal.
     *
     * @param sucursalId sucursal a consultar
     * @param empleadoId empleado a consultar
     * @return conjunto vacío si falta algún id o no hay fila configurada
     */
    public Set<DayOfWeek> diasLaborables(Integer sucursalId, Integer empleadoId) {
        if (sucursalId == null || empleadoId == null) return Set.of();
        return repo.findConfiguracion(sucursalId, empleadoId)
                .map(config -> config.getDias() == null ? Set.<DayOfWeek>of() : config.getDias())
                .orElseGet(Set::of);
    }

    /**
     * Indica si el empleado trabaja ese día en la sucursal.
     *
     * @param sucursalId sucursal a consultar
     * @param empleadoId empleado a consultar
     * @param dia día de la semana a comprobar
     * @return {@code false} si falta el día o no está configurado
     */
    public boolean trabajaElDia(Integer sucursalId, Integer empleadoId, DayOfWeek dia) {
        return dia != null && diasLaborables(sucursalId, empleadoId).contains(dia);
    }

    /**
     * Filtra varios empleados con una sola consulta, para no hacer N+1 al
     * listar los empleados habilitados de un servicio.
     *
     * @param sucursalId sucursal a consultar
     * @param empleadoIds empleados candidatos
     * @param dia día que deben trabajar
     * @return ids de quienes trabajan ese día
     */
    public Set<Integer> empleadosQueTrabajanElDia(Integer sucursalId,
                                                  Collection<Integer> empleadoIds,
                                                  DayOfWeek dia) {
        return filtrar(sucursalId, empleadoIds,
                dias -> dia != null && dias.contains(dia));
    }

    /**
     * Empleados con al menos un día laborable configurado en la sucursal.
     *
     * @param sucursalId sucursal a consultar
     * @param empleadoIds empleados candidatos
     * @return ids de quienes tienen configuración no vacía
     */
    public Set<Integer> empleadosConAlgunDia(Integer sucursalId,
                                             Collection<Integer> empleadoIds) {
        return filtrar(sucursalId, empleadoIds, dias -> !dias.isEmpty());
    }

    /**
     * Aplica una condición a las configuraciones existentes, trayéndolas en una
     * sola consulta. Quienes no tienen fila se consideran sin días laborables.
     *
     * @param sucursalId sucursal a consultar
     * @param empleadoIds empleados candidatos
     * @param condicion predicado sobre el conjunto de días de cada empleado
     * @return ids que cumplen la condición
     */
    private Set<Integer> filtrar(Integer sucursalId, Collection<Integer> empleadoIds,
                                 java.util.function.Predicate<Set<DayOfWeek>> condicion) {
        if (sucursalId == null || empleadoIds == null || empleadoIds.isEmpty()) return Set.of();

        return repo.findPorSucursalYEmpleados(sucursalId, empleadoIds).stream()
                .filter(config -> condicion.test(
                        config.getDias() == null ? Set.of() : config.getDias()))
                .map(config -> config.getId().getEmpleadoId())
                .collect(Collectors.toSet());
    }

    /**
     * Indexa por empleado las configuraciones existentes para no consultar de a
     * una durante el listado.
     *
     * @param sucursalId sucursal a consultar
     * @param empleadoIds empleados incluidos en la pantalla
     * @return mapa por id de empleado; ausente equivale a sin días
     */
    private Map<Integer, Set<DayOfWeek>> diasPorEmpleado(Integer sucursalId,
                                                         Collection<Integer> empleadoIds) {
        if (empleadoIds == null || empleadoIds.isEmpty()) return Map.of();

        return repo.findPorSucursalYEmpleados(sucursalId, empleadoIds).stream()
                .collect(Collectors.toMap(
                        config -> config.getId().getEmpleadoId(),
                        config -> config.getDias() == null ? Set.<DayOfWeek>of() : config.getDias(),
                        (a, b) -> a));
    }

    /**
     * Un mismo día no puede quedar asignado a un empleado en dos sucursales
     * distintas. Se validan todos los empleados del envío con una sola consulta
     * y se informan todas las abreviaturas incompatibles en orden de lunes a
     * domingo.
     *
     * @param sucursalId sucursal que se está configurando
     * @param idsSolicitados empleados incluidos en el cambio
     * @param diasFinales días que se les quiere asignar
     * @throws ConflictException si alguno ya trabaja ese día en otra sucursal vigente
     */
    private void validarSinSolapamientoEntreSucursales(
            Integer sucursalId,
            Set<Integer> idsSolicitados,
            Map<Integer, Set<DayOfWeek>> diasFinales) {

        Map<Integer, Set<DayOfWeek>> ocupadosEnOtras = new HashMap<>();
        for (EmpleadoDiasLaborables config :
                repo.findVigentesEnOtrasSucursales(sucursalId, idsSolicitados)) {
            if (config == null || config.getId() == null) continue;
            Set<DayOfWeek> ocupados = ocupadosEnOtras.computeIfAbsent(
                    config.getId().getEmpleadoId(), ignored -> new HashSet<>());
            if (config.getDias() != null) {
                ocupados.addAll(config.getDias());
            }
        }

        Set<DayOfWeek> incompatibles = new LinkedHashSet<>();
        for (Map.Entry<Integer, Set<DayOfWeek>> entry : diasFinales.entrySet()) {
            Set<DayOfWeek> ocupados = ocupadosEnOtras.get(entry.getKey());
            if (ocupados == null) continue;
            for (DayOfWeek dia : DiasSemanaUtil.ORDEN_SEMANA) {
                if (entry.getValue().contains(dia) && ocupados.contains(dia)) {
                    incompatibles.add(dia);
                }
            }
        }

        if (!incompatibles.isEmpty()) {
            throw new ConflictException("Este empleado ya trabaja en otra sucursal el dia: "
                    + DiasSemanaUtil.aAbreviaturas(incompatibles));
        }
    }

    /**
     * Exige que el principal sea el empleador de la sucursal ya cargada.
     *
     * @param sucursal sucursal con el empleador inicializado
     * @param empleadorEmail email del principal; null se trata como cadena vacía
     * @throws ForbiddenException si no coincide con el empleador
     */
    private void validarEmpleador(Sucursal sucursal, String empleadorEmail) {
        if (!sucursalService.esEmpleadorAca(sucursal, Objects.requireNonNullElse(empleadorEmail, ""))) {
            throw new ForbiddenException("No tenes permisos");
        }
    }
}
