package br.com.marejoias.payment.service;

import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Set<String> CANCELLED_STATUSES =
            Set.of("rejected", "cancelled", "refunded", "charged_back");

    private static final String EXPECTED_CURRENCY = "BRL";

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductSizeRepository productSizeRepository;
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
            // Aprovação tardia de um pedido já cancelado não pode "ressuscitar" o pedido
            if (OrderStatus.CANCELLED.equals(order.getStatus())) {
                throw new IllegalStateException("Pedido cancelado não pode ser aprovado");
            }
            validarPagamento(order, details);
            order.setStatus(OrderStatus.PAID);
        } else if (status != null && CANCELLED_STATUSES.contains(status.toLowerCase(Locale.ROOT))) {
            // Idempotência: um pedido já cancelado não deve devolver estoque novamente
            if (!OrderStatus.CANCELLED.equals(order.getStatus())) {
                estornarEstoque(order);
                order.setStatus(OrderStatus.CANCELLED);
            }
        }

        // 9. Persiste as alterações
        orderRepository.save(order);
    }

    /**
     * Confere a moeda e o valor efetivamente pagos contra o total esperado do pedido.
     * A comparação é feita em centavos com BigDecimal, sem arredondamento e sem perda de precisão.
     */
    private void validarPagamento(Order order, MercadoPagoPaymentDetails details) {
        String currencyId = details.currencyId();
        if (currencyId == null || !EXPECTED_CURRENCY.equalsIgnoreCase(currencyId)) {
            throw new IllegalStateException("Moeda do pagamento incompatível com o pedido (esperado BRL)");
        }

        BigDecimal transactionAmount = details.transactionAmount();
        if (transactionAmount == null || transactionAmount.signum() < 0) {
            throw new IllegalStateException("Valor do pagamento inválido");
        }

        BigDecimal expectedCents = calcularTotalEsperadoEmCentavos(order);

        BigDecimal paidCents;
        try {
            paidCents = transactionAmount.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            // Valores com fração de centavo não são aceites
            throw new IllegalStateException("Valor do pagamento divergente do valor do pedido");
        }

        if (paidCents.compareTo(expectedCents) != 0) {
            throw new IllegalStateException("Valor do pagamento divergente do valor do pedido");
        }
    }

    private BigDecimal calcularTotalEsperadoEmCentavos(Order order) {
        if (order.getTotalAmountCents() == null) {
            throw new IllegalStateException("Valor do pedido inválido");
        }
        int shippingFeeCents = order.getShippingFeeCents() != null ? order.getShippingFeeCents() : 0;
        return BigDecimal.valueOf((long) order.getTotalAmountCents() + shippingFeeCents);
    }

    /**
     * Devolve ao estoque a quantidade de cada item do pedido, usando lock pessimista
     * para evitar corrida com checkouts concorrentes. Deve ser chamado apenas uma vez
     * por pedido (o chamador garante que o status ainda não é CANCELLED).
     */
    private void estornarEstoque(Order order) {
        List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());

        for (OrderItem item : items) {
            if (item.getProduct() == null || item.getSize() == null || item.getQuantity() == null) {
                continue;
            }

            ProductSize productSize = productSizeRepository
                    .findByProductIdAndSizeNameForUpdate(item.getProduct().getId(), item.getSize())
                    .orElseThrow(() -> new IllegalStateException("Tamanho de produto não encontrado para estorno"));

            productSize.setStockQuantity(productSize.getStockQuantity() + item.getQuantity());
            productSizeRepository.save(productSize);
        }
    }
}
