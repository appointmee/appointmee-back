package com.gg.turnlook.features.resenia;

import com.gg.turnlook.common.dto.PaginaDTO;
import com.gg.turnlook.common.dto.VistaPreviaDTO;
import com.gg.turnlook.common.util.PaginacionUtil;
import com.gg.turnlook.features.resenia.dto.ReseniaCrearDTO;
import com.gg.turnlook.features.resenia.dto.ReseniaResponseDTO;
import com.gg.turnlook.features.turno.Turno;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.stream.Collectors;


/**
 * Persistencia de reseñas de turnos finalizados y cálculo de puntuaciones
 * promedio para sucursales, servicios y empleados. Los resúmenes agrupados se
 * resuelven en una sola consulta por lista para evitar N+1.
 */
@Service
public class ReseniaService {


    private final ReseniaRepository reseniaRepo;


    public ReseniaService(ReseniaRepository reseniaRepo) {
        this.reseniaRepo = reseniaRepo;
    }



    /**
     * Guarda la reseña de un turno. La validación de propiedad y de estado
     * REALIZADO se hace en TurnoService antes de llegar acá.
     *
     * @param reseniaDto puntuación, comentario y opción de incluir empleado
     * @param turno turno realizado que se reseña
     */
    public void guardarResenia(ReseniaCrearDTO reseniaDto, Turno turno) {

        // El empleado se toma siempre del turno que se esta reseñando; el cliente
        // no puede elegir otro. El nombre y apellido se copian para conservarlos
        // aunque la cuenta se elimine o se desvincule de la sucursal.
        Integer empleadoId = null;
        String empleadoNombre = null;
        String empleadoApellido = null;

        if (reseniaDto.isIncluirEmpleado()
                && turno.getEmpleado() != null) {
            empleadoId = turno.getEmpleado().getId();
            empleadoNombre = turno.getEmpleado().getNombre();
            empleadoApellido = turno.getEmpleado().getApellido();
        }

        Resenia reseniaFinal = new Resenia(
                reseniaDto.getPuntuacion(), reseniaDto.getComentario(), turno,
                empleadoId, empleadoNombre, empleadoApellido);

        reseniaRepo.save(reseniaFinal);
    }


    /**
     * @param empleadoId empleado a consultar
     * @param sucursalId sucursal de los turnos considerados
     * @return promedio con un decimal, o null si no hay reseñas
     */
    public Double getPuntuacionPromedioEmpleado(Integer empleadoId, Integer sucursalId) {

        Double promedio = reseniaRepo.promedioPuntuacionesEmpleado(empleadoId, sucursalId);

        return promedio == null ? null : Math.round(promedio * 10.0) / 10.0;
    }


    /**
     * @param sucursalId sucursal a consultar
     * @return promedio con un decimal, o null si no hay reseñas
     */
    public Double getPuntuacionPromedioSucursal(Integer sucursalId) {

        Double promedio = reseniaRepo.promedioPuntuacionesSucursal(sucursalId);

        return promedio == null ? null : Math.round(promedio * 10.0) / 10.0;
    }


    /**
     * @param servicioId servicio a consultar
     * @return promedio con un decimal, o null si no hay reseñas
     */
    public Double getPuntuacionPromedioServicio(Integer servicioId) {

        Double promedio = reseniaRepo.promedioPuntuacionesServicio(servicioId);

        return promedio == null ? null : Math.round(promedio * 10.0) / 10.0;
    }


    /**
     * @param empleadoId empleado a consultar
     * @param sucursalId sucursal de los turnos considerados
     * @return cantidad de reseñas del empleado en esa sucursal
     */
    public Long getPuntuacionesTotalesEmpleado(Integer empleadoId, Integer sucursalId) {

        return reseniaRepo.puntuacionesTotalesEmpleado(empleadoId, sucursalId);
    }


    /**
     * @param sucursalId sucursal a consultar
     * @return cantidad total de reseñas
     */
    public Long getPuntuacionesTotalesSucursal(Integer sucursalId) {

        return reseniaRepo.puntuacionesTotalesSucursal(sucursalId);
    }


    /**
     * Promedio con un decimal y cantidad de reseñas de varias sucursales en una
     * sola consulta. Las sucursales sin reseñas no aparecen en el mapa.
     *
     * @param sucursalIds sucursales a consultar
     * @return mapa de sucursalId a su resumen de puntuación
     */
    public Map<Integer, ResumenPuntuacion> getPuntuacionesSucursales(
            List<Integer> sucursalIds) {

        return aMapa(resumenPuntuacionesPorSucursal(sucursalIds), sucursalIds);
    }


    /** @return filas [id, promedio, cantidad]; vacío si no hay ids. */
    private List<Object[]> resumenPuntuacionesPorSucursal(List<Integer> ids) {

        if (ids == null || ids.isEmpty()) return List.of();

        return reseniaRepo.resumenPuntuacionesPorSucursal(ids);
    }


    /** Promedio y cantidad de reseñas de un elemento; promedio null si no tiene. */
    public record ResumenPuntuacion(Double promedio, Long cantidad) {

        /** @return el promedio redondeado a un decimal, o null si no hay reseñas. */
        public Double promedioConUnDecimal() {
            return promedio == null ? null : Math.round(promedio * 10.0) / 10.0;
        }
    }


    /**
     * Resumen de puntuación para una lista de servicios.
     *
     * @param servicioIds servicios a consultar
     * @return mapa de servicioId a su resumen de puntuación
     */
    public Map<Integer, ResumenPuntuacion> getPuntuacionesServicios(
            List<Integer> servicioIds) {

        return aMapa(resumenPuntuacionesPorServicio(servicioIds), servicioIds);
    }


    /**
     * Resumen de puntuación para una lista de empleados, contando solo los
     * turnos atendidos en la sucursal indicada.
     *
     * @param empleadoIds empleados a consultar
     * @param sucursalId sucursal a la que se restringen los turnos
     * @return mapa de empleadoId a su resumen de puntuación
     */
    public Map<Integer, ResumenPuntuacion> getPuntuacionesEmpleados(
            List<Integer> empleadoIds, Integer sucursalId) {

        return aMapa(
                resumenPuntuacionesPorEmpleado(empleadoIds, sucursalId),
                empleadoIds);
    }


    /** @return filas [id, promedio, cantidad]; vacío si no hay ids. */
    private List<Object[]> resumenPuntuacionesPorServicio(List<Integer> ids) {

        if (ids == null || ids.isEmpty()) return List.of();

        return reseniaRepo.resumenPuntuacionesPorServicio(ids);
    }


    /** @return filas [empleadoId, promedio, cantidad]; vacío si no hay ids. */
    private List<Object[]> resumenPuntuacionesPorEmpleado(
            List<Integer> ids, Integer sucursalId) {

        if (ids == null || ids.isEmpty()) return List.of();

        return reseniaRepo.resumenPuntuacionesPorEmpleado(ids, sucursalId);
    }


    /**
     * Convierte las filas agrupadas en un mapa. Si hay filas repetidas para un
     * mismo id se conserva la primera.
     *
     * @param filas filas [id, promedio, cantidad]
     * @param ids ids solicitados; vacío devuelve un mapa vacío
     * @return mapa indexado por id
     */
    private Map<Integer, ResumenPuntuacion> aMapa(List<Object[]> filas,
                                                 List<Integer> ids) {

        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }

        return filas.stream()
                .collect(Collectors.toMap(
                        fila -> ((Number) fila[0]).intValue(),
                        fila -> new ResumenPuntuacion(
                                ((Number) fila[1]).doubleValue(),
                                ((Number) fila[2]).longValue()),
                        (a, b) -> a));
    }


    /**
     * @param servicioId servicio a consultar
     * @return cantidad de reseñas recibidas
     */
    public Long getPuntuacionesTotalesServicio(Integer servicioId) {

        return reseniaRepo.puntuacionesTotalesServicio(servicioId);
    }


    /** Cantidad de reseñas mostradas en la vista previa del detalle. */
    private static final int LIMITE_RESENIAS_DETALLE = 5;


    /**
     * Vista previa del detalle: últimas 5 reseñas, total y flag hayMas. El
     * contrato coincide con VistaPreviaDTO, que el frontend espera con
     * content/hayMas; devolver una lista plana ocultaría las reseñas.
     *
     * @param sucursalId sucursal cuyas reseñas se muestran
     * @return vista previa con el contenido, el total y si hay más páginas
     */
    public VistaPreviaDTO<ReseniaResponseDTO> getReseniasPorSucursal(Integer sucursalId) {

        Page<ReseniaResponseDTO> resultado = reseniaRepo.findPageReseniasPorSucursal(
                sucursalId, PageRequest.of(0, LIMITE_RESENIAS_DETALLE));

        return new VistaPreviaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalElements() > LIMITE_RESENIAS_DETALLE);
    }

    /**
     * Historial completo: 10 reseñas por página, con orden y total resueltos
     * en la base de datos.
     *
     * @param sucursalId sucursal cuyas reseñas se listan
     * @param pagina número de página, normalizado por PaginacionUtil
     * @return página de reseñas con metadatos de paginación
     */
    public PaginaDTO<ReseniaResponseDTO> listarReseniasPaginadas(
            Integer sucursalId, String pagina) {

        Page<ReseniaResponseDTO> resultado = reseniaRepo.findPageReseniasPorSucursal(
                sucursalId,
                PageRequest.of(PaginacionUtil.pagina(pagina), PaginacionUtil.TAMANO_PAGINA));

        return new PaginaDTO<>(
                resultado.getContent(),
                resultado.getTotalElements(),
                resultado.getTotalPages(),
                resultado.getNumber(),
                resultado.getSize());
    }


}








