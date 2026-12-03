package com.gg.turnlook.features.pago;

import com.gg.turnlook.features.pago.comandos.CrearCobroCommand;
import com.gg.turnlook.features.pago.records.CobroCreado;
import com.gg.turnlook.features.pago.records.PagoProveedor;
import com.gg.turnlook.features.ledger.FinancialOperationService;
import com.gg.turnlook.features.ledger.FinancialOperationType;
import com.gg.turnlook.features.payment.PaymentGateway;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.SettlementState;
import com.gg.turnlook.features.payment.comandos.CrearCobroCommand;
import com.gg.turnlook.features.payment.records.CobroCreado;
import com.gg.turnlook.features.payment.records.PagoProveedor;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoService;


import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.features.payment.PaymentGateway;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.records.PagoProveedor;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.TurnoService;
import org.springframework.stereotype.Service;

/** Orquesta el cobro usando solo el puerto de dominio, sin SDK del proveedor. */
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Orquesta el cobro usando solo el puerto de dominio, sin SDK del proveedor.
 *
 * <p>La referencia externa y la clave de idempotencia se derivan del turno. El flujo
 * heredado sigue actualizando el turno y, cuando existe el modelo centralizado, también
 * persiste el pago y sus asientos del ledger.</p>
 */
@Service
public class MercadoPagoService {

    private final TurnoService turnoService;
    private final PaymentGateway paymentGateway;
    private final PagoRepository pagoRepository;
    private final PaymentConfigurationService configurationService;
    private final FinancialOperationService financialOperationService;

    public MercadoPagoService(TurnoService turnoService, PaymentGateway paymentGateway) {
        this(turnoService, paymentGateway, null, null, null);
    }

    @Autowired
    public MercadoPagoService(TurnoService turnoService, PaymentGateway paymentGateway,
                              PagoRepository pagoRepository,
                              PaymentConfigurationService configurationService,
                              FinancialOperationService financialOperationService) {
        this.turnoService = turnoService;
        this.paymentGateway = paymentGateway;
        this.pagoRepository = pagoRepository;
        this.configurationService = configurationService;
        this.financialOperationService = financialOperationService;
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
    @Transactional
    public String pagar(Integer turnoId, String clienteEmail) {
        Turno turno = turnoService.listarTurnoPorId(turnoId);

        if (!turno.getCliente().getEmail().equals(clienteEmail)) {
            throw new ForbiddenException("No tenes permisos");
        }
        if (turno.getEstado() != EstadoTurno.PENDIENTE) {
            throw new ConflictException("Solo se pueden pagar turnos pendientes");
        }

        Servicio servicio = turno.getServicio();
        if (pagoRepository != null) {
            Pago existente = pagoRepository.findByTurnoIdOrderByCreatedAtDesc(turnoId).stream()
                    .filter(pago -> ("pago-turno-" + turnoId).equals(pago.getIdempotencyKey()))
                    .findFirst().orElse(null);
            if (existente != null && existente.getCheckoutUrl() != null) {
                return existente.getCheckoutUrl();
            }
            if (configurationService != null) {
                configurationService.obtenerSandbox(servicio.getSucursal());
            }
        }
        CobroCreado cobro = paymentGateway.crearCobro(new CrearCobroCommand(
                turnoId,
                servicio.getPrecio(),
                "ARS",
                servicio.getNombre(),
                clienteEmail,
                "pago-turno-" + turnoId,
                servicio.getSucursal() == null ? null : servicio.getSucursal().getId()));
        if (pagoRepository != null) {
            Pago pago = new Pago();
            pago.setTurno(turno);
            pago.setSucursal(servicio.getSucursal());
            pago.setExternalReference(String.valueOf(turnoId));
            pago.setProvider("MERCADOPAGO");
            pago.setProviderPaymentId(cobro.proveedorReferencia());
            pago.setPaymentState(cobro.estado());
            pago.setSettlementState(SettlementState.NOT_DUE);
            pago.setAmount(servicio.getPrecio());
            pago.setCurrency("ARS");
            pago.setIdempotencyKey("pago-turno-" + turnoId);
            pago.setCheckoutUrl(cobro.initPoint());
            pagoRepository.save(pago);
        }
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

        Pago interno = pagoRepository.findByExternalReference(pago.externalReference())
                .orElseThrow(() -> new IllegalArgumentException("El pago no existe en AppointMee"));
        Integer turnoId = interno.getTurno().getId();
        if (pago.estado() == PaymentState.CAPTURED || pago.estado() == PaymentState.FAILED) {
            cobroService.confirmarCobro(interno.getId(), pago.proveedorReferencia(), pago.estado());
        }

        return switch (pago.estado()) {
            case CAPTURED -> {
                EstadoTurno estado = turnoService.setearPagoAprobado(turnoId);
                actualizarPagoCentralizado(pago, PaymentState.CAPTURED,
                        SettlementState.HELD_POLICY, FinancialOperationType.APPROVED);
                yield estado == EstadoTurno.CONFIRMADO || estado == EstadoTurno.REALIZADO
                        ? "Pago aprobado. Turno confirmado"
                        : "Pago aprobado, pero el turno no pudo confirmarse por su estado actual";
            }
            case FAILED -> {
                EstadoTurno estado = turnoService.setearPagoRechazado(turnoId);
                actualizarPagoCentralizado(pago, PaymentState.FAILED,
                        SettlementState.NOT_DUE, FinancialOperationType.PAYMENT_FAILED);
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
                actualizarPagoCentralizado(pago, PaymentState.CHARGED_BACK,
                        SettlementState.REFUNDED, FinancialOperationType.CHARGED_BACK);
                yield "Contracargo recibido; turno sin cambios";
            }
            case REFUNDED, CANCELED -> {
                turnoService.verificarTurnoParaWebhook(turnoId);
                yield "Estado de pago recibido sin cambios";
            }
        };
    }

    private void actualizarPagoCentralizado(PagoProveedor proveedor, PaymentState estado,
                                            SettlementState liquidacion,
                                            FinancialOperationType operacion) {
        if (pagoRepository == null || financialOperationService == null
                || proveedor.externalReference() == null) {
            return;
        }
        pagoRepository.findByExternalReference(proveedor.externalReference()).ifPresent(pago -> {
            if (pago.getPaymentState() != estado || pago.getSettlementState() != liquidacion) {
                financialOperationService.cambiarEstado(pago, estado, liquidacion, operacion,
                        proveedor.proveedorReferencia(), "MERCADOPAGO");
            }
        });
    }
}
