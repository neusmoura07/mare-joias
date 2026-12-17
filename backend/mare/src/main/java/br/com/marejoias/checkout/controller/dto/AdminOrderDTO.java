package br.com.marejoias.checkout.controller.dto;

import br.com.marejoias.checkout.domain.entity.OrderStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * DTO administrativo de pedido. Expõe apenas nome e e-mail do cliente,
 * nunca CPF, cpfHash ou senha (LGPD).
 */
public record AdminOrderDTO(
        UUID id,
        OrderStatus status,
        Integer totalAmountCents,
        Integer shippingFeeCents,
        Integer discountCents,
        String couponCode,
        String shippingAddress,
        String paymentGatewayId,
        String customerName,
        String customerEmail,
        LocalDateTime createdAt,
        List<OrderItemHistoryDTO> items
) {}
