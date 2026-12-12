package com.gg.turnlook.features.solicitud.empleado;

import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.usuario.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;





/**
 * Crea invitaciones de empleado sin que {@code SucursalService} dependa directamente
 * de {@code SolicitudEmpleadoService} (y evita la dependencia circular inversa).
 */
@Service
public class GestionEmpleadoService {


    private final SolicitudEmpleadoRepository solicitudEmpleadoRepo;
    private final NotificacionEventosService notificaciones;



    /**
     * Inicializa el servicio con el repositorio de solicitudes.
     *
     * @param solicitudRepo repositorio de invitaciones
     */
    public GestionEmpleadoService(SolicitudEmpleadoRepository solicitudRepo, NotificacionEventosService notificaciones) {
        this.solicitudEmpleadoRepo = solicitudRepo;
        this.notificaciones = notificaciones;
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
    @Transactional
    public void enviarSolicitud(Usuario empleado, Sucursal sucursal){

        if (solicitudEmpleadoRepo.existsByEmpleadoIdAndSucursalIdAndEstado(
                empleado.getId(), sucursal.getId(), EstadoSolicitud.PENDIENTE)) {
            throw new ConflictException(
                    "El usuario ya tiene una solicitud pendiente de esta sucursal");
        }

        SolicitudEmpleado solicitud = new SolicitudEmpleado(sucursal, empleado);

        solicitudEmpleadoRepo.save(solicitud);
        notificaciones.invitacionEnviada(solicitud);
    }
}
