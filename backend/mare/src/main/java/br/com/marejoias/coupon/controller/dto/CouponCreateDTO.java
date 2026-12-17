package br.com.marejoias.coupon.controller.dto;

import br.com.marejoias.coupon.domain.entity.DiscountType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record CouponCreateDTO(
        @NotBlank(message = "O código do cupom é obrigatório")
        @Size(max = 50, message = "O código do cupom deve ter no máximo 50 caracteres")
        String code,

        @NotNull(message = "O tipo de desconto é obrigatório")
        DiscountType discountType,

        @NotNull(message = "O valor do desconto é obrigatório")
        @Min(value = 1, message = "O valor do desconto deve ser maior que zero")
        Integer discountValue,

        Boolean firstPurchaseOnly,

        @Min(value = 0, message = "O valor mínimo do pedido não pode ser negativo")
        Integer minOrderCents,

        @Min(value = 1, message = "O limite de usos deve ser maior que zero")
        Integer maxUses,

        LocalDateTime expiresAt,

        Boolean isActive
) {}
