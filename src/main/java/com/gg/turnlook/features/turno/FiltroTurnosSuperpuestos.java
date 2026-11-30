package com.gg.turnlook.features.turno;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Elimina turnos superpuestos dentro de una misma agenda, conservando el más reciente.
 *
 * <p>El criterio de creación es {@code fechaReserva} (equivalente a createdAt en el modelo).
 * La comparación nunca cruza grupos: cliente o empleado, según el contexto. Se trabajan
 * componentes conexos de intervalos, por lo que las superposiciones encadenadas se resuelven
 * como un único conjunto. La lista devuelta mantiene el orden de la consulta original:
 * solo se omiten los turnos ocultos, no se reordenan los visibles.
 */
public final class FiltroTurnosSuperpuestos {

    /** Por fechaReserva y, si coincide, por id: la reserva posterior prevalece. */
    private static final Comparator<Turno> MAS_RECIENTE =
            Comparator.comparing(Turno::getFechaReserva,
                            Comparator.nullsFirst(Comparator.naturalOrder()))
                    .thenComparing(Turno::getId,
                            Comparator.nullsFirst(Comparator.naturalOrder()));

    private FiltroTurnosSuperpuestos() {
    }

    /**
     * Conserva los turnos de cada grupo que no quedan ocultos por uno posterior.
     *
     * @param turnos lista de agenda en el orden devuelto por la consulta
     * @param grupo  función que devuelve el cliente o el empleado al que pertenece el turno
     * @return la lista original sin los turnos superpuestos por una reserva más reciente
     */
    public static List<Turno> conservarVisibles(
            List<Turno> turnos, Function<Turno, Integer> grupo) {
        if (turnos == null || turnos.size() < 2) {
            return turnos == null ? List.of() : turnos;
        }

        Map<ClaveGrupo, List<Turno>> porGrupo = turnos.stream()
                .collect(Collectors.groupingBy(t -> claveGrupo(t, grupo)));

        Set<Integer> descartados = new HashSet<>();
        for (List<Turno> delGrupo : porGrupo.values()) {
            descartados.addAll(descartarEnGrupo(delGrupo));
        }

        // Se filtra la lista original para no alterar el orden de la consulta.
        return turnos.stream()
                .filter(t -> t.getId() == null || !descartados.contains(t.getId()))
                .toList();
    }

    /** Id del cliente/empleado; si falta, un grupo propio para no compararlo con otros. */
    private static ClaveGrupo claveGrupo(Turno turno, Function<Turno, Integer> grupo) {
        Integer id = grupo.apply(turno);
        if (id != null) return new ClaveGrupo(false, id);
        if (turno.getId() != null) return new ClaveGrupo(true, turno.getId());
        return new ClaveGrupo(true, System.identityHashCode(turno));
    }

    private record ClaveGrupo(boolean individual, Integer id) {
    }

    /**
     * Une intervalos conectados: basta comparar el inicio con el mayor fin del componente.
     * Si el inicio coincide con ese fin, los intervalos son consecutivos y no se superponen.
     *
     * @param turnos turnos de un mismo cliente o empleado
     * @return ids de los turnos que quedan ocultos por el más reciente de cada componente
     */
    private static Set<Integer> descartarEnGrupo(List<Turno> turnos) {
        if (turnos.size() < 2) return Set.of();

        List<Turno> ordenados = new ArrayList<>(turnos);
        ordenados.sort(Comparator.comparing(Turno::getFechaHora,
                Comparator.nullsFirst(Comparator.naturalOrder())));

        Set<Integer> descartados = new HashSet<>();
        List<Turno> componente = new ArrayList<>();
        Turno ganador = null;
        LocalDateTime finComponente = null;

        for (Turno actual : ordenados) {
            LocalDateTime inicio = actual.getFechaHora();
            LocalDateTime fin = fin(actual);

            boolean conectado = inicio != null && fin != null && finComponente != null
                    && inicio.isBefore(finComponente);

            if (!conectado) {
                descartarComponente(componente, ganador, descartados);
                componente.clear();
                ganador = actual;
                finComponente = fin;
            } else {
                finComponente = fin.isAfter(finComponente) ? fin : finComponente;
                if (MAS_RECIENTE.compare(actual, ganador) > 0) ganador = actual;
            }
            componente.add(actual);
        }
        descartarComponente(componente, ganador, descartados);
        return descartados;
    }

    /**
     * Marca como ocultos todos los turnos del componente salvo el ganador.
     *
     * @param componente  intervalos conectados que compiten entre sí
     * @param ganador     turno más reciente del componente
     * @param descartados conjunto acumulado de ids a ocultar
     */
    private static void descartarComponente(
            List<Turno> componente, Turno ganador, Set<Integer> descartados) {
        if (ganador == null) return;
        for (Turno turno : componente) {
            if (!Objects.equals(turno.getId(), ganador.getId())) {
                descartados.add(turno.getId());
            }
        }
    }

    /**
     * @param turno turno cuyo intervalo se quiere acotar
     * @return fin estimado según la duración del servicio, o el propio inicio si
     *         la duración no es válida
     */
    private static LocalDateTime fin(Turno turno) {
        LocalDateTime inicio = turno.getFechaHora();
        if (inicio == null) return null;
        Integer duracion = turno.getServicio() == null ? null : turno.getServicio().getDuracion();
        if (duracion == null || duracion <= 0) return inicio;
        return inicio.plusMinutes(duracion);
    }
}
