package br.com.marejoias.coupon.controller.dto;

public record CouponValidationResponseDTO(
        boolean valid,
        String code,
        Integer discountCents,
        Integer finalTotalCents,
        String message
) {}
