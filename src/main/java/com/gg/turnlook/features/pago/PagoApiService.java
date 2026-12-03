package com.gg.turnlook.features.pago;

import com.gg.turnlook.features.pago.comandos.PayoutCommand;
import com.gg.turnlook.features.pago.comandos.RefundCommand;
import com.gg.turnlook.features.pago.records.PayoutResult;
import com.gg.turnlook.features.ledger.FinancialOperationService;
import com.gg.turnlook.features.ledger.FinancialOperationType;
import com.gg.turnlook.features.pago.dto.PagoResponseDTO;
import com.gg.turnlook.features.pago.dto.PayoutRequestDTO;
import com.gg.turnlook.features.pago.dto.ReembolsoResponseDTO;
import com.gg.turnlook.features.pago.dto.RefundRequestDTO;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.PayoutProvider;
import com.gg.turnlook.features.payment.SettlementState;
import com.gg.turnlook.features.payment.comandos.PayoutCommand;
import com.gg.turnlook.features.payment.comandos.RefundCommand;
import com.gg.turnlook.features.payment.records.PayoutResult;
import com.gg.turnlook.features.payout.PaymentRelease;
import com.gg.turnlook.features.payout.PaymentReleaseRepository;
import com.gg.turnlook.features.payout.PayoutStatus;
import com.gg.turnlook.features.payout.ReleaseStatus;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalRepository;
import com.gg.turnlook.features.sucursal.SucursalService;


import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.pago.dto.PagoResponseDTO;
import com.gg.turnlook.features.pago.dto.PayoutRequestDTO;
import com.gg.turnlook.features.pago.dto.RefundRequestDTO;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalRepository;
import com.gg.turnlook.features.sucursal.SucursalService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestación de consulta, liquidación y reembolso de pagos centralizados.
 *
 * <p>Toda transición de estado se delega en {@link FinancialOperationService} para que quede
 * registrada en el ledger append-only; este servicio nunca modifica los estados directamente.</p>
 */
@Service
@Transactional(readOnly = true)
public class PagoApiService {

    /** Actor used by flows triggered by events, where there is no authenticated user. */
    private static final String ACTOR_SISTEMA = "SISTEMA";

    private final PagoRepository pagoRepository;
    private final PaymentReleaseRepository releaseRepository;
    private final SucursalRepository sucursalRepository;
    private final SucursalService sucursalService;
    private final PayoutProvider payoutProvider;
    private final FinancialOperationService financialOperationService;

    public PagoApiService(PagoRepository pagoRepository,
                          PaymentReleaseRepository releaseRepository,
                          SucursalRepository sucursalRepository,
                          SucursalService sucursalService,
                          PayoutProvider payoutProvider,
                          FinancialOperationService financialOperationService) {
        this.pagoRepository = pagoRepository;
        this.releaseRepository = releaseRepository;
        this.sucursalRepository = sucursalRepository;
        this.sucursalService = sucursalService;
        this.payoutProvider = payoutProvider;
        this.financialOperationService = financialOperationService;
    }

    /**
     * Lista los pagos visibles según el rol del usuario autenticado.
     *
     * <p>El administrador ve todos; el cliente solo los de sus turnos; el resto consulta
     * las sucursales donde pertenece. Las sucursales inactivas se incluyen para no perder
     * el historial financiero.</p>
     *
     * @param email email del usuario autenticado
     * @return pagos autorizados, ordenados por la consulta de cada repositorio
     */
    public List<PagoResponseDTO> listarMios(String email) {
        if (esAdmin()) {
            return pagoRepository.findAll().stream().map(this::mapear).toList();
        }
        if (tieneRol("ROLE_CLIENTE")) {
            return pagoRepository.findByTurnoClienteEmail(email).stream().map(this::mapear).toList();
        }
        List<Integer> sucursales = sucursalRepository.findIdsSucursalesDelUsuario(email);
        if (sucursales.isEmpty()) {
            return List.of();
        }
        return pagoRepository.findBySucursalIdIn(sucursales).stream().map(this::mapear).toList();
    }

    /**
     * Devuelve el detalle financiero de un pago si el usuario tiene permiso de lectura.
     *
     * @param pagoId identificador del pago
     * @param email email del usuario autenticado
     * @return estado de cobro, liquidación y datos del turno asociado
     * @throws NotFoundException si el pago no existe
     * @throws ForbiddenException si el usuario no es cliente, sucursal ni administrador
     */
    public PagoResponseDTO detalle(Integer pagoId, String email) {
        Pago pago = buscar(pagoId);
        verificarLectura(pago, email);
        return mapear(pago);
    }

    /**
     * Solicita la transferencia de un pago retenido a la sucursal acreedora.
     *
     * <p>La orden se prepara automáticamente al realizarse el turno, pero esta operación
     * es la aprobación manual obligatoria. Solo una respuesta {@link PayoutStatus#PAID}
     * permite cambiar a {@link SettlementState#RELEASED}.</p>
     *
     * @param pagoId pago a liquidar
     * @param email email del empleador o administrador que opera
     * @param request motivo de la liquidación
     * @return pago con su estado de liquidación actualizado
     * @throws NotFoundException si el pago no existe
     * @throws ForbiddenException si el usuario no puede operar sobre la sucursal
     * @throws ConflictException si el pago no está retenido o ya se solicitó la liquidación
     */
    @Transactional
    public PagoResponseDTO liquidar(Integer pagoId, String email, PayoutRequestDTO request) {
        Pago pago = buscar(pagoId);
        verificarEscritura(pago, email);
        if (pago.getPaymentState() != PaymentState.CAPTURED
                || (pago.getSettlementState() != SettlementState.HELD_POLICY
                    && pago.getSettlementState() != SettlementState.RELEASE_PENDING)) {
            throw new ConflictException("El pago no está listo para liquidar");
        }

        String idempotencia = "payout-" + pago.getId();
        if (releaseRepository.existsByIdempotencyKey(idempotencia)
                && releaseRepository.findByIdempotencyKey(idempotencia).isEmpty()) {
            throw new ConflictException("La liquidación ya fue solicitada");
        }
        PaymentRelease liberacion = releaseRepository.findByIdempotencyKey(idempotencia)
                .orElseGet(() -> {
                    PaymentRelease nueva = nuevaOrden(pago, pago.getAmount(), ReleaseStatus.PENDING,
                            request.reason(), idempotencia, null);
                    financialOperationService.cambiarEstado(pago, PaymentState.CAPTURED,
                            SettlementState.RELEASE_PENDING,
                            FinancialOperationType.RELEASE_REQUESTED, null, email);
                    PaymentRelease guardada = releaseRepository.saveAndFlush(nueva);
                    return guardada == null ? nueva : guardada;
                });
        if (liberacion.getStatus() == ReleaseStatus.RELEASED) {
            throw new ConflictException("La liquidación ya fue confirmada");
        }
        if (liberacion.getStatus() != ReleaseStatus.PENDING) {
            throw new ConflictException("La liquidación no está pendiente de aprobación");
        }

        PayoutResult resultado = payoutProvider.pay(new PayoutCommand(
                pago.getAmount(),
                pago.getSucursal().getId(),
                "PAYOUT-" + pago.getId(),
                idempotencia));
        if (resultado == null || resultado.status() != PayoutStatus.PAID) {
            liberacion.setStatus(ReleaseStatus.FAILED);
            liberacion.setProviderReference(resultado == null ? null : resultado.providerReference());
            releaseRepository.save(liberacion);
            throw new ConflictException("La liquidación no fue confirmada por el proveedor");
        }

        liberacion.setStatus(ReleaseStatus.RELEASED);
        liberacion.setProviderReference(resultado.providerReference());
        liberacion.setReleasedAt(LocalDateTime.now());
        releaseRepository.save(liberacion);

        if (pago.getSettlementState() != SettlementState.RELEASE_PENDING) {
            financialOperationService.cambiarEstado(pago, PaymentState.CAPTURED,
                    SettlementState.RELEASE_PENDING, FinancialOperationType.RELEASE_REQUESTED,
                    null, email);
        }
        financialOperationService.cambiarEstado(pago, PaymentState.CAPTURED,
                    SettlementState.RELEASED, FinancialOperationType.RELEASED,
                    resultado.providerReference(), email);
        return mapear(pago);
    }

    /**
     * Reembolsa total o parcialmente un pago que ya tiene una liquidación registrada.
     *
     * <p>La referencia del proveedor se toma de la primera orden del pago. La clave de
     * idempotencia incluye el importe para que dos reembolsos parciales distintos no se
     * confundan; el resultado se escribe en el ledger con el estado anterior del pago.</p>
     *
     * @param pagoId pago a reembolsar
     * @param email email del empleador o administrador que opera
     * @param request monto y motivo del reembolso
     * @return pago con el estado de liquidación actualizado
     * @throws NotFoundException si el pago no existe
     * @throws ForbiddenException si el usuario no puede operar sobre la sucursal
     * @throws BadRequestException si el monto no es positivo o supera el importe del pago
     * @throws ConflictException si no hay una liquidación previa o el proveedor no completó el reembolso
     */
    @Transactional
    public PagoResponseDTO reembolsar(Integer pagoId, String email, RefundRequestDTO request) {
        Pago pago = buscar(pagoId);
        verificarEscritura(pago, email);
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("El monto del reembolso debe ser mayor a cero");
        }
        if (request.amount().compareTo(pago.getAmount()) != 0) {
            throw new BadRequestException("Solo se permiten reembolsos por el importe total del pago");
        }

        String referencia = releaseRepository.findByPagoIdOrderByIdAsc(pago.getId()).stream()
                .map(PaymentRelease::getProviderReference)
                .filter(r -> r != null && !r.isBlank())
                .findFirst()
                .orElseThrow(() -> new ConflictException("No hay una liquidación para reembolsar"));

        String idempotencia = "refund-" + pago.getId() + "-" + request.amount().toPlainString();
        PayoutResult resultado = payoutProvider.refund(new RefundCommand(
                referencia, request.amount(), request.reason(), idempotencia));
        if (resultado == null
                || (resultado.status() != PayoutStatus.REFUNDED
                    && resultado.status() != PayoutStatus.PAID)) {
            throw new ConflictException("No se pudo completar el reembolso");
        }

        financialOperationService.cambiarEstado(pago, pago.getPaymentState(),
                SettlementState.REFUNDED, FinancialOperationType.REFUNDED,
                resultado.providerReference(), email);
        registrarAuditoriaReembolso(pago, request.amount(), request.reason(), idempotencia,
                resultado.providerReference());
        return mapear(pago);
    }

    /**
     * Liquidación automática disparada por el evento de turno REALIZADO.
     *
     * <p>Crea la orden en estado {@code PENDING} y deja el pago en
     * {@link SettlementState#RELEASE_PENDING}. La transferencia solo se ejecuta después
     * de la aprobación manual en {@link #liquidar(Integer, String, PayoutRequestDTO)}.</p>
     *
     * @param turnoId turno que pasó a REALIZADO
     */
    @Transactional
    public void liquidarPorTurnoRealizado(Integer turnoId) {
        Pago pago = pagoRepository.findByTurnoIdOrderByCreatedAtDesc(turnoId).stream()
                .filter(candidato -> candidato.getPaymentState() == PaymentState.CAPTURED)
                .findFirst()
                .orElse(null);
        if (pago == null || pago.getSettlementState() != SettlementState.HELD_POLICY) {
            return;
        }

        String idempotencia = "payout-" + pago.getId();
        if (releaseRepository.existsByIdempotencyKey(idempotencia)) {
            return;
        }

        PaymentRelease orden = nuevaOrden(pago, pago.getAmount(), ReleaseStatus.PENDING,
                "Turno realizado", idempotencia, null);
        releaseRepository.saveAndFlush(orden);
        financialOperationService.cambiarEstado(pago, PaymentState.CAPTURED,
                SettlementState.RELEASE_PENDING, FinancialOperationType.RELEASE_REQUESTED,
                null, ACTOR_SISTEMA);

        // La orden queda pendiente hasta que un empleador o administrador la apruebe.
    }

    /**
     * Reembolso automático disparado por el evento de turno CANCELADO.
     *
     * <p>Un turno cancelado antes de realizarse no debe generar payout: las órdenes
     * todavía pendientes se cancelan y el importe capturado se devuelve al cliente
     * con su correspondiente auditoría.</p>
     *
     * @param turnoId turno cancelado
     */
    @Transactional
    public void reembolsarPorTurnoCancelado(Integer turnoId) {
        Pago pago = pagoRepository.findByTurnoIdOrderByCreatedAtDesc(turnoId).stream()
                .filter(candidato -> candidato.getPaymentState() == PaymentState.CAPTURED
                        || candidato.getSettlementState() == SettlementState.RELEASED)
                .findFirst()
                .orElse(null);
        if (pago == null || pago.getSettlementState() == SettlementState.REFUNDED) {
            return;
        }

        for (PaymentRelease orden : releaseRepository.findByPagoIdOrderByIdAsc(pago.getId())) {
            if (orden.getStatus() == ReleaseStatus.PENDING) {
                orden.setStatus(ReleaseStatus.CANCELED);
                releaseRepository.save(orden);
            }
        }
        reembolsarAutomatico(pago, pago.getAmount(), "Turno cancelado");
    }

    /**
     * Reembolso automático disparado por el evento de pago rechazado por el proveedor.
     *
     * @param turnoId turno cuyo pago fue rechazado
     */
    @Transactional
    public void reembolsarPorPagoRechazado(Integer turnoId) {
        Pago pago = pagoRepository.findByTurnoIdOrderByCreatedAtDesc(turnoId).stream()
                .filter(candidato -> candidato.getPaymentState() == PaymentState.FAILED)
                .findFirst()
                .orElse(null);
        if (pago == null || pago.getSettlementState() == SettlementState.REFUNDED) {
            return;
        }
        reembolsarAutomatico(pago, pago.getAmount(), "Pago rechazado");
    }

    /**
     * Consulta el historial de reembolsos de un pago, auditado en {@link PaymentRelease}.
     *
     * @param pagoId pago consultado
     * @param email email del usuario autenticado
     * @return reembolsos parciales y totales en orden de creación
     */
    public List<ReembolsoResponseDTO> listarReembolsos(Integer pagoId, String email) {
        Pago pago = buscar(pagoId);
        verificarLectura(pago, email);
        return releaseRepository
                .findByPagoIdAndStatusOrderByIdAsc(pagoId, ReleaseStatus.REFUNDED).stream()
                .map(orden -> new ReembolsoResponseDTO(orden.getId(), pagoId, orden.getAmount(),
                        orden.getReason(), orden.getProviderReference(), orden.getRequestedAt()))
                .toList();
    }

    /**
     * Ejecuta un reembolso simulado y deja constancia de cada transición en el ledger.
     *
     * @param pago      pago a devolver
     * @param monto     importe a reembolsar (parcial o total)
     * @param motivo    motivo registrado en la auditoría
     */
    private void reembolsarAutomatico(Pago pago, BigDecimal monto, String motivo) {
        String idempotencia = "refund-" + pago.getId() + "-" + monto.toPlainString();
        if (releaseRepository.existsByIdempotencyKey(idempotencia)) {
            return;
        }
        String referencia = referenciaReembolsable(pago);
        financialOperationService.cambiarEstado(pago, pago.getPaymentState(),
                SettlementState.REFUND_PENDING, FinancialOperationType.REFUND_REQUESTED,
                referencia, ACTOR_SISTEMA);

        PayoutResult resultado = payoutProvider.refund(new RefundCommand(
                referencia, monto, motivo, idempotencia));
        if (resultado == null
                || (resultado.status() != PayoutStatus.REFUNDED
                    && resultado.status() != PayoutStatus.PAID)) {
            throw new ConflictException("No se pudo completar el reembolso");
        }

        registrarAuditoriaReembolso(pago, monto, motivo, idempotencia,
                resultado.providerReference());
        financialOperationService.cambiarEstado(pago, pago.getPaymentState(),
                SettlementState.REFUNDED, FinancialOperationType.REFUNDED,
                resultado.providerReference(), ACTOR_SISTEMA);
    }

    /** Referencia de la orden original sobre la que se aplica el reembolso. */
    private String referenciaReembolsable(Pago pago) {
        return releaseRepository.findByPagoIdOrderByIdAsc(pago.getId()).stream()
                .map(PaymentRelease::getProviderReference)
                .filter(referencia -> referencia != null && !referencia.isBlank())
                .findFirst()
                .orElse(pago.getProviderPaymentId() != null
                        ? pago.getProviderPaymentId() : "PAYOUT-" + pago.getId());
    }

    /** Escribe la orden de reembolso en el historial de {@link PaymentRelease}. */
    private void registrarAuditoriaReembolso(Pago pago, BigDecimal monto, String motivo,
                                             String idempotencia, String providerReference) {
        PaymentRelease auditoria = nuevaOrden(pago, monto, ReleaseStatus.REFUNDED, motivo,
                idempotencia, providerReference);
        auditoria.setReleasedAt(LocalDateTime.now());
        releaseRepository.saveAndFlush(auditoria);
    }

    /** Construye una orden de pago/reembolso con los datos comunes del cobro. */
    private PaymentRelease nuevaOrden(Pago pago, BigDecimal monto, ReleaseStatus estado,
                                      String motivo, String idempotencia, String providerReference) {
        PaymentRelease orden = new PaymentRelease();
        orden.setPago(pago);
        orden.setTurnoId(pago.getTurno().getId());
        orden.setAmount(monto);
        orden.setReason(motivo);
        orden.setStatus(estado);
        orden.setIdempotencyKey(idempotencia);
        orden.setProviderReference(providerReference);
        orden.setRequestedAt(LocalDateTime.now());
        return orden;
    }

    /**
     * Busca el pago o falla con 404.
     *
     * @param pagoId identificador del pago
     * @return entidad persistida
     * @throws NotFoundException si no existe
     */
    private Pago buscar(Integer pagoId) {
        return pagoRepository.findById(pagoId)
                .orElseThrow(() -> new NotFoundException("Pago no encontrado"));
    }

    /**
     * Autoriza la lectura a administradores, al cliente del turno o a personal de la sucursal.
     *
     * @param pago pago consultado
     * @param email email del usuario autenticado
     * @throws ForbiddenException si no hay relación con el pago
     */
    private void verificarLectura(Pago pago, String email) {
        if (esAdmin()) {
            return;
        }
        if (pago.getTurno().getCliente() != null
                && email.equals(pago.getTurno().getCliente().getEmail())) {
            return;
        }
        if (sucursalService.enSucursal(email, pago.getSucursal())) {
            return;
        }
        throw new ForbiddenException("No tenes permisos sobre este pago");
    }

    /**
     * Limita la liquidación y el reembolso al empleador de la sucursal acreedora o al admin.
     *
     * <p>Los empleados comunes pueden consultar, pero no mover fondos.</p>
     *
     * @param pago pago a operar
     * @param email email del usuario autenticado
     * @throws ForbiddenException si el usuario no tiene permiso de escritura
     */
    private void verificarEscritura(Pago pago, String email) {
        if (esAdmin() || sucursalService.esEmpleadorAca(pago.getSucursal(), email)) {
            return;
        }
        throw new ForbiddenException("Solo el empleador de la sucursal puede operar sobre este pago");
    }

    /** Indica si el usuario autenticado tiene rol de administrador. */
    private boolean esAdmin() {
        return tieneRol("ROLE_ADMINISTRADOR");
    }

    /**
     * Consulta el rol en el contexto de seguridad, sin depender del tipo de autenticación.
     *
     * @param rol autoridad a buscar, por ejemplo {@code ROLE_ADMINISTRADOR}
     * @return {@code true} si está presente
     */
    private boolean tieneRol(String rol) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> rol.equals(authority.getAuthority()));
    }

    /**
     * Convierte la entidad al contrato público, sin incluir credenciales del proveedor.
     *
     * @param pago pago a proyectar
     * @return DTO con estados financieros y datos del turno
     */
    private PagoResponseDTO mapear(Pago pago) {
        return new PagoResponseDTO(
                pago.getId(),
                pago.getTurno().getId(),
                pago.getTurno().getFechaHora(),
                pago.getTurno().getServicio() == null ? null : pago.getTurno().getServicio().getNombre(),
                pago.getSucursal().getId(),
                pago.getSucursal().getNombre(),
                pago.getAmount(),
                pago.getCurrency(),
                pago.getPaymentState(),
                pago.getSettlementState(),
                pago.getProviderPaymentId(),
                pago.getExternalReference(),
                pago.getCreatedAt(),
                pago.getCapturedAt());
    }
}
