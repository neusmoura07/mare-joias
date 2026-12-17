package br.com.marejoias.payment.service;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MercadoPagoWebhookVerifierTest {

    private static final String SECRET = "test-webhook-secret-mare-joias";
    private static final String REQUEST_ID = "req-123";
    private static final String TS = "1704908010";

    private final MercadoPagoWebhookVerifier verifier = new MercadoPagoWebhookVerifier(SECRET);

    private String calculateSignature(String dataId, String requestId, String ts) throws Exception {
        String manifest = "id:" + dataId.toLowerCase(Locale.ROOT)
                + ";request-id:" + requestId
                + ";ts:" + ts
                + ";";

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        byte[] hash = mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    @Test
    void shouldAcceptValidSignatureWithAlphanumericDataId() throws Exception {
        String dataId = "AbC123";
        String signature = "ts=" + TS + ",v1=" + calculateSignature(dataId, REQUEST_ID, TS);

        assertDoesNotThrow(() -> verifier.verify(signature, REQUEST_ID, dataId));
    }

    @Test
    void shouldTrimWhitespaceAroundWebhookSecret() throws Exception {
        MercadoPagoWebhookVerifier verifierWithWhitespace =
                new MercadoPagoWebhookVerifier("  " + SECRET + " \n");
        String signature = "ts=" + TS + ",v1=" + calculateSignature("123", REQUEST_ID, TS);

        assertDoesNotThrow(() -> verifierWithWhitespace.verify(signature, " " + REQUEST_ID + " ", " 123 "));
    }

    @Test
    void shouldRejectMissingSignature() {
        assertThrows(SecurityException.class, () -> verifier.verify(null, REQUEST_ID, "123"));
        assertThrows(SecurityException.class, () -> verifier.verify("", REQUEST_ID, "123"));
    }

    @Test
    void shouldRejectMissingRequestId() {
        assertThrows(SecurityException.class, () -> verifier.verify("ts=" + TS + ",v1=abc", null, "123"));
        assertThrows(SecurityException.class, () -> verifier.verify("ts=" + TS + ",v1=abc", "  ", "123"));
    }

    @Test
    void shouldRejectMissingDataId() {
        assertThrows(SecurityException.class, () -> verifier.verify("ts=" + TS + ",v1=abc", REQUEST_ID, null));
        assertThrows(SecurityException.class, () -> verifier.verify("ts=" + TS + ",v1=abc", REQUEST_ID, " "));
    }

    @Test
    void shouldRejectMalformedSignatureWithoutTs() {
        assertThrows(SecurityException.class,
                () -> verifier.verify("v1=abc123", REQUEST_ID, "123"));
    }

    @Test
    void shouldRejectMalformedSignatureWithoutV1() {
        assertThrows(SecurityException.class,
                () -> verifier.verify("ts=" + TS, REQUEST_ID, "123"));
    }

    @Test
    void shouldRejectInvalidHmac() {
        assertThrows(SecurityException.class,
                () -> verifier.verify("ts=" + TS + ",v1=assinatura-invalida", REQUEST_ID, "123"));
    }

    @Test
    void shouldRejectSignatureComputedWithDifferentSecret() throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("outro-segredo".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] hash = mac.doFinal(("id:123;request-id:" + REQUEST_ID + ";ts:" + TS + ";")
                .getBytes(StandardCharsets.UTF_8));

        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(String.format("%02x", b));
        }

        String signature = "ts=" + TS + ",v1=" + hex;
        assertThrows(SecurityException.class, () -> verifier.verify(signature, REQUEST_ID, "123"));
    }
}
