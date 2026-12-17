package br.com.marejoias.payment.controller.dto;

import br.com.marejoias.checkout.domain.entity.Order;

import java.util.UUID;

public record OrderPaymentSyncDTO(
        UUID orderId,
        String status,
        String paymentGatewayId
) {
    public static OrderPaymentSyncDTO from(Order order) {
        return new OrderPaymentSyncDTO(
                order.getId(),
                order.getStatus() != null ? order.getStatus().name() : null,
                order.getPaymentGatewayId()
        );
    }
}
