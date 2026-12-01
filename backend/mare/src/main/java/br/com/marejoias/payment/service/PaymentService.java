package br.com.marejoias.payment.service;

import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Set<String> CANCELLED_STATUSES =
            Set.of("rejected", "cancelled", "refunded", "charged_back");

    private final OrderRepository orderRepository;
    private final MercadoPagoWebhookVerifier webhookVerifier;
    private final MercadoPagoPaymentService mercadoPagoPaymentService;

    @Transactional
    public void processWebhook(String xSignature, String xRequestId, String dataId, String eventType) {
        // 1. Valida a assinatura HMAC antes de qualquer consulta ou escrita
        webhookVerifier.verify(xSignature, xRequestId, dataId);

        // 2. Ignora eventos que não sejam de pagamento (ex.: merchant_order)
        if (eventType != null && !"payment".equalsIgnoreCase(eventType)) {
            return;
        }

        // 3. data.id deve ser o ID numérico do pagamento no Mercado Pago
        Long paymentId;
        try {
            paymentId = Long.parseLong(dataId);
        } catch (NumberFormatException e) {
            throw new NumberFormatException("ID de pagamento inválido");
        }

        // 4. Nunca confia no status do corpo: consulta o pagamento real na API
        MercadoPagoPaymentDetails details = mercadoPagoPaymentService.getPaymentDetails(paymentId);

        // 5. Localiza o pedido pela referência externa (externalReference)
        Order order = orderRepository.findById(details.orderId())
                .orElseThrow(() -> new IllegalArgumentException("Pedido não encontrado"));

        // 6. Trava de idempotência contra pagamento duplo
        if (OrderStatus.PAID.equals(order.getStatus())) {
            throw new IllegalStateException("Este pedido já foi pago anteriormente");
        }

        // 7. Persiste o ID do pagamento no gateway
        order.setPaymentGatewayId(details.paymentId());

        // 8. Mapeia o status real do Mercado Pago
        String status = details.status();
        if (status != null && "approved".equalsIgnoreCase(status)) {
            order.setStatus(OrderStatus.PAID);
        } else if (status != null && CANCELLED_STATUSES.contains(status.toLowerCase(java.util.Locale.ROOT))) {
            order.setStatus(OrderStatus.CANCELLED);
        }

        // 9. Persiste as alterações
        orderRepository.save(order);
    }
}
