package com.gg.turnlook.features.pago;

import com.gg.turnlook.features.payment.PaymentGateway;
import com.gg.turnlook.features.payment.comandos.CrearCobroCommand;
import com.gg.turnlook.features.payment.records.CobroCreado;
import com.gg.turnlook.features.payment.records.PagoProveedor;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoService;


import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoService;
import org.springframework.stereotype.Service;

/**
 * Orquesta el cobro usando solo el puerto de dominio, sin SDK del proveedor.
 *
 * <p>Este es el contrato heredado: la referencia externa y la clave de idempotencia se derivan
 * del turno, y el webhook actualiza el estado del turno. No crea entidades {@link Pago} ni
 * asientos del ledger; esas operaciones pertenecen a la API centralizada.</p>
 */
@Service
public class MercadoPagoService {

    private final TurnoService turnoService;
    private final PaymentGateway paymentGateway;

    public MercadoPagoService(TurnoService turnoService, PaymentGateway paymentGateway) {
        this.turnoService = turnoService;
        this.paymentGateway = paymentGateway;
    }

    /**
     * Inicia el cobro de un turno pendiente y devuelve el enlace de checkout del proveedor.
     *
     * <p>La referencia externa y la clave de idempotencia se derivan del ID del turno para
     * conservar el contrato heredado del webhook: {@code external_reference} se interpreta
     * como turnoId al recibir la notificación.</p>
     *
     * @param turnoId identificador del turno a pagar
     * @param clienteEmail email autenticado, que debe coincidir con el cliente del turno
     * @return URL de pago provista por el adaptador
     * @throws ForbiddenException si el email no pertenece al cliente del turno
     * @throws ConflictException si el turno no está pendiente
     * @throws PaymentProviderException si el proveedor rechaza la creación del cobro
     */
    public String pagar(Integer turnoId, String clienteEmail) {
        Turno turno = turnoService.listarTurnoPorId(turnoId);

        if (!turno.getCliente().getEmail().equals(clienteEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
        if (turno.getEstado() != EstadoTurno.PENDIENTE) {
            throw new ConflictException("Solo se pueden pagar turnos pendientes");
        }

        Servicio servicio = turno.getServicio();
        CobroCreado cobro = paymentGateway.crearCobro(new CrearCobroCommand(
                turnoId,
                servicio.getPrecio(),
                "ARS",
                servicio.getNombre(),
                clienteEmail,
                "pago-turno-" + turnoId));
        return cobro.initPoint();
    }

    /**
     * Consulta el pago al proveedor y traduce su estado a una transición del turno.
     *
     * <p>Los eventos pendientes o atrasados no revierten estados finales: solo se consulta
     * el turno para responder al proveedor sin alterarlo.</p>
     *
     * @param pagoId identificador del pago en Mercado Pago
     * @return mensaje descriptivo del resultado aplicado
     * @throws IllegalArgumentException si falta la referencia externa o no es numérica
     * @throws PaymentProviderException si falla la consulta al proveedor
     */
    public String procesarWebhook(Long pagoId) {
        PagoProveedor pago = paymentGateway.consultarPago(String.valueOf(pagoId));
        if (pago.externalReference() == null || pago.externalReference().isBlank()) {
            throw new IllegalArgumentException("El pago no referencia un turno");
        }

        final Integer turnoId;
        try {
            turnoId = Integer.valueOf(pago.externalReference());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("La referencia del turno no es válida", exception);
        }

        return switch (pago.estado()) {
            case CAPTURED -> {
                EstadoTurno estado = turnoService.setearPagoAprobado(turnoId);
                yield estado == EstadoTurno.CONFIRMADO || estado == EstadoTurno.REALIZADO
                        ? "Pago aprobado. Turno confirmado"
                        : "Pago aprobado, pero el turno no pudo confirmarse por su estado actual";
            }
            case FAILED -> {
                EstadoTurno estado = turnoService.setearPagoRechazado(turnoId);
                yield estado == EstadoTurno.PAGO_RECHAZADO
                        ? "Pago rechazado"
                        : "Resultado de pago recibido; turno no modificado";
            }
            case AUTHORIZED, CREATED -> {
                EstadoTurno estado = turnoService.verificarTurnoParaWebhook(turnoId);
                if (estado == EstadoTurno.CONFIRMADO || estado == EstadoTurno.REALIZADO
                        || estado == EstadoTurno.PAGO_RECHAZADO) {
                    yield "El turno ya tiene un estado final; se ignoró el estado pendiente atrasado";
                }
                yield "Pago pendiente de resolución";
            }
            case CHARGED_BACK -> {
                turnoService.verificarTurnoParaWebhook(turnoId);
                yield "Contracargo recibido; turno sin cambios";
            }
            case REFUNDED, CANCELED -> {
                turnoService.verificarTurnoParaWebhook(turnoId);
                yield "Estado de pago recibido sin cambios";
            }
        };
    }
}
