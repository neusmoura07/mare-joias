package br.com.marejoias.payment.controller;

import br.com.marejoias.payment.controller.dto.PaymentWebhookDTO;
import br.com.marejoias.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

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
            // Assinatura HMAC inválida ou ausente (HTTP 401)
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", e.getMessage() != null ? e.getMessage() : "Assinatura inválida"));

        } catch (NumberFormatException e) {
            // data.id não numérico (HTTP 400)
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("message", e.getMessage() != null ? e.getMessage() : "ID de pagamento inválido"));

        } catch (IllegalArgumentException e) {
            // Pedido não encontrado ou referência externa inválida (HTTP 404)
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", e.getMessage()));

        } catch (IllegalStateException e) {
            // Pagamento duplo (HTTP 422)
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(Map.of("message", e.getMessage()));
        }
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
