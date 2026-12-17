package br.com.marejoias.payment.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

@Component
public class MercadoPagoWebhookVerifier {

    private final String webhookSecret;

    public MercadoPagoWebhookVerifier(@Value("${mercadopago.webhook-secret}") String webhookSecret) {
        this.webhookSecret = webhookSecret != null ? webhookSecret.trim() : null;
    }

    /**
     * Valida a assinatura HMAC-SHA256 enviada pelo Mercado Pago no cabeçalho {@code x-signature}.
     *
     * @throws SecurityException se o segredo não estiver configurado, se faltar algum dado obrigatório
     *                           ou se a assinatura não conferir.
     */
    public void verify(String xSignature, String xRequestId, String dataId) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new SecurityException("Segredo do webhook não configurado");
        }

        if (isBlank(xSignature) || isBlank(xRequestId) || isBlank(dataId)) {
            throw new SecurityException("Cabeçalhos obrigatórios do webhook ausentes");
        }

        String ts = null;
        String v1 = null;

        for (String part : xSignature.split(",")) {
            String[] keyValue = part.trim().split("=", 2);
            if (keyValue.length != 2) {
                continue;
            }

            String key = keyValue[0].trim();
            String value = keyValue[1].trim();

            if ("ts".equals(key)) {
                ts = value;
            } else if ("v1".equals(key)) {
                v1 = value;
            }
        }

        if (isBlank(ts) || isBlank(v1)) {
            throw new SecurityException("Assinatura do webhook inválida");
        }

        String manifest = "id:" + dataId.trim().toLowerCase(Locale.ROOT)
                + ";request-id:" + xRequestId.trim()
                + ";ts:" + ts
                + ";";

        String expectedSignature = hmacSha256Hex(manifest, webhookSecret);

        boolean matches = MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                v1.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)
        );

        if (!matches) {
            throw new SecurityException("Assinatura do webhook inválida");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);

            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }

            return hex.toString();
        } catch (Exception e) {
            throw new SecurityException("Falha ao calcular a assinatura do webhook", e);
        }
    }
}
