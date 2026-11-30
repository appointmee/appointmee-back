package com.gg.turnlook.features.webhook;

import com.gg.turnlook.features.mercadopago.MercadoPagoProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Valida la cabecera {@code x-signature} de los webhooks de Mercado Pago (US-PAGO-C04).
 *
 * <p>Formato de la cabecera: {@code ts=<epoch>,v1=<hex>}. El HMAC-SHA256 se calcula sobre
 * el manifiesto canónico {@code id:<data.id>;request-id:<x-request-id>;ts:<ts>;} con el
 * secreto de la aplicación. La comparación es de tiempo constante. Un secreto vacío, un
 * timestamp ausente o un id faltante fallan cerrado.</p>
 */
@Service
@AllArgsConstructor
public class WebhookFirmaService {

    private static final String ALGORITMO = "HmacSHA256";

    private final MercadoPagoProperties properties;

    /**
     * Valida la firma recibida.
     *
     * @param cabecera valor de {@code x-signature}
     * @param requestId valor de {@code x-request-id}, puede estar ausente
     * @param dataId identificador del pago informado en {@code data.id}
     * @return {@code true} sólo si la firma corresponde al manifiesto y al secreto
     */
    public boolean esValida(String cabecera, String requestId, String dataId) {
        String secreto = properties.getWebhookSecret();
        if (cabecera == null || cabecera.isBlank() || secreto == null || secreto.isBlank()
                || dataId == null || dataId.isBlank()) {
            return false;
        }
        Optional<String> ts = valor(cabecera, "ts");
        Optional<String> v1 = valor(cabecera, "v1");
        if (ts.isEmpty() || v1.isEmpty()) {
            return false;
        }
        try {
            String manifesto = "id:" + dataId.trim().toLowerCase(Locale.ROOT) + ";"
                    + (requestId == null || requestId.isBlank()
                        ? "" : "request-id:" + requestId.trim() + ";")
                    + "ts:" + ts.get() + ";";
            String esperado = hmac(manifesto, secreto);
            return MessageDigest.isEqual(
                    esperado.getBytes(StandardCharsets.UTF_8),
                    v1.get().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            // Nunca se loggea el secreto ni la firma recibida.
            return false;
        }
    }

    /** Extrae un componente de una cabecera con formato {@code clave=valor,clave=valor}. */
    private Optional<String> valor(String cabecera, String clave) {
        for (String parte : cabecera.split(",")) {
            String[] par = parte.trim().split("=", 2);
            if (par.length == 2 && clave.equals(par[0].trim())) {
                return Optional.of(par[1].trim());
            }
        }
        return Optional.empty();
    }

    private String hmac(String manifesto, String secreto) throws Exception {
        Mac mac = Mac.getInstance(ALGORITMO);
        mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), ALGORITMO));
        return HexFormat.of().formatHex(
                mac.doFinal(manifesto.getBytes(StandardCharsets.UTF_8)));
    }
}
