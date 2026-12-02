package br.com.marejoias.payment.controller.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record MercadoPagoPaymentDetails(
        String paymentId,
        UUID orderId,
        String status,
        BigDecimal transactionAmount,
        String currencyId
) {}
