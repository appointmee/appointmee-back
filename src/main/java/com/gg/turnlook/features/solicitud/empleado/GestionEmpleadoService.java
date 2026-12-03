package com.gg.turnlook.features.solicitud.empleado;

import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.usuario.Usuario;
import org.springframework.stereotype.Service;





/**
 * Crea invitaciones de empleado sin que {@code SucursalService} dependa directamente
 * de {@code SolicitudEmpleadoService} (y evita la dependencia circular inversa).
 * Solo necesita el repositorio, por lo que no orquesta otros servicios.
 */
@Service
public class GestionEmpleadoService {


    /** Repositorio de invitaciones, único colaborador de esta clase. */
    private final SolicitudEmpleadoRepository solicitudEmpleadoRepo;



    /**
     * Inicializa el servicio con el repositorio de solicitudes.
     *
     * @param solicitudRepo repositorio de invitaciones
     */
    public GestionEmpleadoService(SolicitudEmpleadoRepository solicitudRepo) {
        this.solicitudEmpleadoRepo = solicitudRepo;
    }



    /**
     * Envía una invitación de la sucursal al usuario, si no hay una pendiente.
     * La aprobación o el rechazo posteriores permiten enviar otra invitación.
     *
     * @param empleado usuario invitado
     * @param sucursal sucursal que invita
     * @throws ConflictException si ya existe una solicitud pendiente para esa
     *         combinación de empleado y sucursal
     */
    public void enviarSolicitud(Usuario empleado, Sucursal sucursal){

        if (solicitudEmpleadoRepo.existsByEmpleadoIdAndSucursalIdAndEstado(
                empleado.getId(), sucursal.getId(), EstadoSolicitud.PENDIENTE)) {
            throw new ConflictException(
                    "El usuario ya tiene una solicitud pendiente de esta sucursal");
        }

        SolicitudEmpleado solicitud = new SolicitudEmpleado(sucursal, empleado);

        solicitudEmpleadoRepo.save(solicitud);
    }
}
