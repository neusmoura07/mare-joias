package br.com.marejoias.payment.service;

import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.notification.service.OrderNotificationService;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import br.com.marejoias.payment.controller.dto.OrderPaymentSyncDTO;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private static final Set<String> CANCELLED_STATUSES =
            Set.of("rejected", "cancelled", "refunded", "charged_back");

    private static final String EXPECTED_CURRENCY = "BRL";

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductSizeRepository productSizeRepository;
    private final MercadoPagoWebhookVerifier webhookVerifier;
    private final MercadoPagoPaymentService mercadoPagoPaymentService;
    private final OrderNotificationService orderNotificationService;

    @Transactional
    public void processWebhook(String xSignature, String xRequestId, String dataId, String eventType) {
        // 1. Valida a assinatura HMAC antes de qualquer consulta ou escrita
        webhookVerifier.verify(xSignature, xRequestId, dataId);

        // 2. Ignora eventos que não sejam de pagamento (ex.: merchant_order / topic_merchant_order_wh)
        if (eventType != null && !"payment".equalsIgnoreCase(eventType)) {
            log.info("Webhook ignorado por tipo não-pagamento. eventType={} dataId={}", eventType, dataId);
            return;
        }

        // 3. data.id deve ser o ID numérico do pagamento no Mercado Pago
        Long paymentId;
        try {
            paymentId = Long.parseLong(dataId.trim());
        } catch (NumberFormatException e) {
            throw new NumberFormatException("ID de pagamento inválido");
        }

        // 4. Nunca confia no status do corpo: consulta o pagamento real na API
        MercadoPagoPaymentDetails details = mercadoPagoPaymentService.getPaymentDetails(paymentId);

        // 5. Localiza o pedido pela referência externa (externalReference)
        Order order = orderRepository.findById(details.orderId())
                .orElseThrow(() -> new IllegalArgumentException("Pedido não encontrado"));

        // 6. Trava de idempotência contra pagamento duplo (aceita reentrega do mesmo paymentId já aprovado)
        if (OrderStatus.PAID.equals(order.getStatus())) {
            if (details.paymentId() != null && details.paymentId().equals(order.getPaymentGatewayId())) {
                log.info("Webhook idempotente ignorado para pagamento já confirmado. orderId={} paymentId={}",
                        order.getId(), details.paymentId());
                return;
            }
            throw new IllegalStateException("Este pedido já foi pago anteriormente");
        }

        OrderStatus previousStatus = order.getStatus();
        aplicarDetalhesPagamento(order, details);
        orderRepository.save(order);
        log.info("Pedido atualizado via webhook. orderId={} paymentId={} status={}",
                order.getId(), order.getPaymentGatewayId(), order.getStatus());

        if (!OrderStatus.PAID.equals(previousStatus) && OrderStatus.PAID.equals(order.getStatus())) {
            orderNotificationService.notifyOrderPaid(order);
        }
    }

    /**
     * Sincroniza o status de pagamento de um pedido pendente consultando de forma autoritativa
     * a API do Mercado Pago. Exige autenticação e validação de posse (dono do pedido ou ADMIN).
     */
    @Transactional
    public OrderPaymentSyncDTO syncOrderPayment(UUID orderId, String paymentIdParam, Authentication authentication) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("Pedido não encontrado"));

        validarPossePedido(order, authentication);

        // Pedidos que já saíram de PENDING não precisam reconsultar o gateway
        if (!OrderStatus.PENDING.equals(order.getStatus())) {
            return OrderPaymentSyncDTO.from(order);
        }

        Optional<MercadoPagoPaymentDetails> detailsOpt = resolvePaymentDetailsForSync(order, paymentIdParam);
        if (detailsOpt.isEmpty()) {
            return OrderPaymentSyncDTO.from(order);
        }

        MercadoPagoPaymentDetails details = detailsOpt.get();
        if (!order.getId().equals(details.orderId())) {
            throw new AccessDeniedException("Pagamento não pertence ao pedido informado.");
        }

        OrderStatus previousStatus = order.getStatus();
        aplicarDetalhesPagamento(order, details);
        orderRepository.save(order);
        log.info("Pedido sincronizado com o Mercado Pago. orderId={} paymentId={} status={}",
                order.getId(), order.getPaymentGatewayId(), order.getStatus());

        if (!OrderStatus.PAID.equals(previousStatus) && OrderStatus.PAID.equals(order.getStatus())) {
            orderNotificationService.notifyOrderPaid(order);
        }

        return OrderPaymentSyncDTO.from(order);
    }

    private Optional<MercadoPagoPaymentDetails> resolvePaymentDetailsForSync(Order order, String paymentIdParam) {
        if (paymentIdParam != null && !paymentIdParam.isBlank()) {
            String trimmed = paymentIdParam.trim();
            try {
                Long paymentId = Long.parseLong(trimmed);
                return Optional.of(mercadoPagoPaymentService.getPaymentDetails(paymentId));
            } catch (NumberFormatException ignored) {
                // Parâmetros não numéricos (ex.: fluxo simulado DEV-...) caem na busca segura por external_reference
            }
        }

        return mercadoPagoPaymentService.findLatestPaymentByExternalReference(order.getId());
    }

    private void validarPossePedido(Order order, Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new AccessDeniedException("Você não tem permissão para consultar este pedido.");
        }

        boolean isAdmin = authentication.getAuthorities() != null
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));

        if (isAdmin) {
            return;
        }

        String ownerEmail = order.getUser() != null ? order.getUser().getEmail() : null;
        if (ownerEmail == null || !ownerEmail.equalsIgnoreCase(authentication.getName())) {
            throw new AccessDeniedException("Você não tem permissão para consultar este pedido.");
        }
    }

    private void aplicarDetalhesPagamento(Order order, MercadoPagoPaymentDetails details) {
        // Persiste o ID do pagamento no gateway
        order.setPaymentGatewayId(details.paymentId());

        // Mapeia o status real do Mercado Pago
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

    /**
     * {@code Order.totalAmountCents} já armazena o valor total do pedido incluindo {@code shippingFeeCents}
     * (calculado em {@code CheckoutService.processCheckout}), portanto não deve somar o frete novamente.
     */
    private BigDecimal calcularTotalEsperadoEmCentavos(Order order) {
        if (order.getTotalAmountCents() == null || order.getTotalAmountCents() < 0) {
            throw new IllegalStateException("Valor do pedido inválido");
        }
        return BigDecimal.valueOf(order.getTotalAmountCents());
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

            UUID productId = item.getProduct().getId();
            String color = item.getColor();
            ProductSize productSize;
            if (color != null && !color.isBlank()) {
                productSize = productSizeRepository
                        .findByProductIdAndSizeNameAndColorForUpdate(productId, item.getSize(), color)
                        .orElseThrow(() -> new IllegalStateException("Tamanho de produto não encontrado para estorno"));
            } else {
                productSize = productSizeRepository
                        .findByProductIdAndSizeNameForUpdate(productId, item.getSize())
                        .orElseThrow(() -> new IllegalStateException("Tamanho de produto não encontrado para estorno"));
            }

            productSize.setStockQuantity(productSize.getStockQuantity() + item.getQuantity());
            productSizeRepository.save(productSize);
        }
    }
}
