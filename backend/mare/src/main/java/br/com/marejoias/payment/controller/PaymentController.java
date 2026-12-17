package br.com.marejoias.payment.controller;

import br.com.marejoias.payment.controller.dto.OrderPaymentSyncDTO;
import br.com.marejoias.payment.controller.dto.PaymentSyncRequestDTO;
import br.com.marejoias.payment.controller.dto.PaymentWebhookDTO;
import br.com.marejoias.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    private final PaymentService paymentService;

    @PostMapping("/webhook")
    public ResponseEntity<?> handleWebhook(
            @RequestHeader(value = "x-signature", required = false) String xSignature,
            @RequestHeader(value = "x-request-id", required = false) String xRequestId,
            @RequestParam(value = "data.id", required = false) String queryDataId,
            @RequestParam(value = "type", required = false) String queryType,
            @RequestBody(required = false) PaymentWebhookDTO webhookDTO) {

        String dataId = resolveDataId(queryDataId, webhookDTO);
        String eventType = resolveEventType(queryType, webhookDTO);

        try {
            paymentService.processWebhook(xSignature, xRequestId, dataId, eventType);
            return ResponseEntity.ok().build();

        } catch (SecurityException e) {
            // Assinatura HMAC inválida ou ausente (HTTP 401) — nunca logar x-signature nem o segredo
            log.warn("Webhook recusado (401). eventType={} dataId={} requestId={} reason={}",
                    eventType, dataId, xRequestId, e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", e.getMessage() != null ? e.getMessage() : "Assinatura inválida"));

        } catch (NumberFormatException e) {
            // data.id não numérico (HTTP 400)
            log.warn("Webhook recusado (400). eventType={} dataId={} requestId={} reason={}",
                    eventType, dataId, xRequestId, e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("message", e.getMessage() != null ? e.getMessage() : "ID de pagamento inválido"));

        } catch (IllegalArgumentException e) {
            // Pedido não encontrado ou referência externa inválida (HTTP 404)
            log.warn("Webhook recusado (404). eventType={} dataId={} requestId={} reason={}",
                    eventType, dataId, xRequestId, e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", e.getMessage()));

        } catch (IllegalStateException e) {
            // Pagamento duplo ou divergência de valor/moeda (HTTP 422)
            log.warn("Webhook recusado (422). eventType={} dataId={} requestId={} reason={}",
                    eventType, dataId, xRequestId, e.getMessage());
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/orders/{orderId}/sync")
    public ResponseEntity<OrderPaymentSyncDTO> syncOrderPayment(
            @PathVariable UUID orderId,
            @RequestBody(required = false) PaymentSyncRequestDTO request,
            Authentication authentication) {
        String paymentId = request != null ? request.paymentId() : null;
        return ResponseEntity.ok(paymentService.syncOrderPayment(orderId, paymentId, authentication));
    }

    private String resolveDataId(String queryDataId, PaymentWebhookDTO webhookDTO) {
        if (queryDataId != null && !queryDataId.isBlank()) {
            return queryDataId;
        }
        if (webhookDTO != null && webhookDTO.data() != null) {
            return webhookDTO.data().id();
        }
        return null;
    }

    private String resolveEventType(String queryType, PaymentWebhookDTO webhookDTO) {
        if (queryType != null && !queryType.isBlank()) {
            return queryType;
        }
        if (webhookDTO != null) {
            return webhookDTO.type();
        }
        return null;
    }
}
