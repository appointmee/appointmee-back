package com.gg.turnlook.features.payout;

import com.gg.turnlook.features.payment.PayoutProvider;
import com.gg.turnlook.features.payment.comandos.PayoutCommand;
import com.gg.turnlook.features.payment.comandos.RefundCommand;
import com.gg.turnlook.features.payment.records.PayoutResult;


import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Adapter de liquidación para el prototipo académico: persiste la orden y devuelve
 * el resultado como si la transferencia se hubiera realizado. No mueve dinero real.
 *
 * <p>Se activa por defecto; para desactivarlo basta con configurar
 * {@code app.pagos.payout.mock=false} al incorporar un proveedor real.</p>
 */
@Component
@ConditionalOnProperty(name = "app.pagos.payout.mock", havingValue = "true", matchIfMissing = true)
public class MockPayoutAdapter implements PayoutProvider {

    private final PayoutStore store;

    public MockPayoutAdapter(PayoutStore store) {
        this.store = store;
    }

    /**
     * Devuelve la orden previa si la clave de idempotencia ya existe; si no, la registra.
     *
     * @param command importe, sucursal, referencia y clave de idempotencia
     * @return resultado con referencia simulada del proveedor
     */
    @Override
    public PayoutResult pay(PayoutCommand command) {
        return store.findByIdempotencyKey(command.idempotencyKey())
                .map(this::mapear)
                .orElseGet(() -> {
                    String referencia = command.reference() != null
                            ? command.reference()
                            : "MockPayout-" + UUID.randomUUID();
                    PayoutRecord guardado = store.save(new PayoutRecord(
                            referencia,
                            PayoutStatus.PAID,
                            command.amount(),
                            command.sucursalId(),
                            command.idempotencyKey(),
                            "MOCK-" + UUID.randomUUID(),
                            LocalDateTime.now(),
                            "Liquidación simulada"));
                    return mapear(guardado);
                });
    }

    /**
     * Consulta la orden simulada por su referencia.
     *
     * @param payoutReference referencia de la orden
     * @return estado registrado, o {@link PayoutStatus#PENDING} si no existe
     */
    @Override
    public PayoutStatus getStatus(String payoutReference) {
        return store.findByReference(payoutReference)
                .map(PayoutRecord::status)
                .orElse(PayoutStatus.PENDING);
    }

    /**
     * Reembolsa una orden registrada; sin orden previa devuelve un resultado fallido.
     *
     * <p>La clave de idempotencia evita generar un segundo reembolso ante reintentos.</p>
     *
     * @param command orden original, importe, motivo y clave de idempotencia
     * @return resultado con estado {@code REFUNDED} o {@code FAILED}
     */
    @Override
    public PayoutResult refund(RefundCommand command) {
        return store.findByIdempotencyKey(command.idempotencyKey())
                .map(this::mapear)
                .orElseGet(() -> {
                    PayoutRecord original = store.findByReference(command.payoutReference()).orElse(null);
                    if (original == null) {
                        return new PayoutResult(command.payoutReference(), PayoutStatus.FAILED,
                                "MOCK-REEMBOLSO-SIN-ORDEN", LocalDateTime.now());
                    }
                    return mapear(store.save(new PayoutRecord(
                            original.reference(),
                            PayoutStatus.REFUNDED,
                            command.amount(),
                            original.sucursalId(),
                            command.idempotencyKey(),
                            "MOCK-REFUND-" + UUID.randomUUID(),
                            LocalDateTime.now(),
                            command.reason())));
                });
    }

    /**
     * Proyecta el registro persistido al resultado del puerto.
     *
     * @param record registro del store
     * @return resultado sin el importe ni la clave de idempotencia internos
     */
    private PayoutResult mapear(PayoutRecord record) {
        return new PayoutResult(record.reference(), record.status(),
                record.providerReference(), record.processedAt());
    }
}
