package com.gg.turnlook.common.util;


import com.gg.turnlook.common.exception.BadRequestException;

import java.time.DayOfWeek;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;


/**
 * Utilidades de conversión y validación de días de semana para la API y persistencia.
 * Centraliza alias aceptados, orden semanal y reglas distintas entre días de apertura y días laborables.
 */
public final class DiasSemanaUtil {


    /// Orden de la semana usado siempre para mostrar y devolver los dias (lunes a domingo).

    public static final List<DayOfWeek> ORDEN_SEMANA = List.of(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
            DayOfWeek.SUNDAY
    );


    /// Nombres aceptados en la API: el del enum en ingles y su alias en castellano.

    private static final Map<String, DayOfWeek> NOMBRES = Map.ofEntries(
            Map.entry("MONDAY", DayOfWeek.MONDAY),
            Map.entry("LUNES", DayOfWeek.MONDAY),
            Map.entry("TUESDAY", DayOfWeek.TUESDAY),
            Map.entry("MARTES", DayOfWeek.TUESDAY),
            Map.entry("WEDNESDAY", DayOfWeek.WEDNESDAY),
            Map.entry("MIERCOLES", DayOfWeek.WEDNESDAY),
            Map.entry("MIÉRCOLES", DayOfWeek.WEDNESDAY),
            Map.entry("THURSDAY", DayOfWeek.THURSDAY),
            Map.entry("JUEVES", DayOfWeek.THURSDAY),
            Map.entry("FRIDAY", DayOfWeek.FRIDAY),
            Map.entry("VIERNES", DayOfWeek.FRIDAY),
            Map.entry("SATURDAY", DayOfWeek.SATURDAY),
            Map.entry("SABADO", DayOfWeek.SATURDAY),
            Map.entry("SÁBADO", DayOfWeek.SATURDAY),
            Map.entry("SUNDAY", DayOfWeek.SUNDAY),
            Map.entry("DOMINGO", DayOfWeek.SUNDAY)
    );


    /// Abreviaturas usadas en los mensajes de error de asignaciones.
    private static final Map<DayOfWeek, String> ABREVIATURAS = Map.of(
            DayOfWeek.MONDAY, "LU",
            DayOfWeek.TUESDAY, "MA",
            DayOfWeek.WEDNESDAY, "MI",
            DayOfWeek.THURSDAY, "JU",
            DayOfWeek.FRIDAY, "VI",
            DayOfWeek.SATURDAY, "SA",
            DayOfWeek.SUNDAY, "DO");


    private DiasSemanaUtil() {
    }


    /// Convierte un nombre de dia en DayOfWeek, o null si el nombre no es valido.
    /// No tira excepcion: se usa al leer la columna de la base, que puede tener
    /// valores raros si alguien la edito a mano desde el panel.

    public static DayOfWeek aDia(String nombre) {

        if (nombre == null || nombre.isBlank()) return null;

        return NOMBRES.get(nombre.trim().toUpperCase(Locale.ROOT));
    }


    /// Convierte los nombres de los dias (MONDAY, LUNES, lunes, etc.) en un Set de DayOfWeek.

    public static Set<DayOfWeek> aDias(List<String> nombres) {

        if (nombres == null || nombres.isEmpty()) {
            throw new BadRequestException("Debe seleccionar al menos un dia de apertura");
        }

        Set<DayOfWeek> dias = new LinkedHashSet<>();

        for (String nombre : nombres) {

            if (nombre == null || nombre.isBlank()) {
                throw new BadRequestException("El dia de apertura no puede estar vacio");
            }

            DayOfWeek dia = NOMBRES.get(nombre.trim().toUpperCase(Locale.ROOT));

            if (dia == null) {
                throw new BadRequestException("El dia de apertura '" + nombre + "' no es valido");
            }

            dias.add(dia);
        }

        if (dias.isEmpty()) {
            throw new BadRequestException("Debe seleccionar al menos un dia de apertura");
        }

        return dias;
    }


    /// Convierte los dias laborables de un empleado. A diferencia de los dias de
    /// apertura, el conjunto vacio es valido: un empleado nuevo no trabaja
    /// ningun dia hasta que el empleador lo configure.
    /// Los duplicados se descartan y los nombres se validan con las mismas
    /// alias que los dias de apertura.

    public static Set<DayOfWeek> aDiasLaborables(List<String> nombres) {

        if (nombres == null) {
            throw new BadRequestException("La lista de dias laborables es obligatoria");
        }

        Set<DayOfWeek> dias = new LinkedHashSet<>();

        for (String nombre : nombres) {

            DayOfWeek dia = aDia(nombre);

            if (dia == null) {
                throw new BadRequestException("El dia laborable '" + nombre + "' no es valido");
            }

            dias.add(dia);
        }

        return dias;
    }


    /// Devuelve los dias de apertura ordenados de lunes a domingo.
    /// Si la sucursal todavia no tiene dias cargados se devuelven los 7 (abre todos los dias).

    public static List<String> aNombres(Set<DayOfWeek> dias) {

        if (dias == null || dias.isEmpty()) {
            return ORDEN_SEMANA.stream().map(DayOfWeek::name).toList();
        }

        return ORDEN_SEMANA.stream()
                .filter(dias::contains)
                .map(DayOfWeek::name)
                .toList();
    }


    /// Los dias laborables vacios se devuelven vacios: a diferencia de los
    /// dias de apertura, "sin dias" no significa "todos los dias".

    public static List<String> aNombresLaborables(Set<DayOfWeek> dias) {

        if (dias == null || dias.isEmpty()) {
            return List.of();
        }

        return ORDEN_SEMANA.stream()
                .filter(dias::contains)
                .map(DayOfWeek::name)
                .toList();
    }

    /// Devuelve las abreviaturas (LU, MA, ...) en orden de lunes a domingo.
    public static String aAbreviaturas(Collection<DayOfWeek> dias) {

        if (dias == null || dias.isEmpty()) {
            return "";
        }

        return ORDEN_SEMANA.stream()
                .filter(dias::contains)
                .map(ABREVIATURAS::get)
                .collect(java.util.stream.Collectors.joining(", "));
    }


}
