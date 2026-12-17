package br.com.marejoias.coupon.controller.dto;

import br.com.marejoias.coupon.domain.entity.Coupon;
import br.com.marejoias.coupon.domain.entity.DiscountType;

import java.time.LocalDateTime;
import java.util.UUID;

public record CouponDTO(
        UUID id,
        String code,
        DiscountType discountType,
        Integer discountValue,
        Boolean firstPurchaseOnly,
        Integer minOrderCents,
        Integer maxUses,
        Integer currentUses,
        LocalDateTime expiresAt,
        Boolean isActive,
        LocalDateTime createdAt
) {
    public static CouponDTO from(Coupon coupon) {
        return new CouponDTO(
                coupon.getId(),
                coupon.getCode(),
                coupon.getDiscountType(),
                coupon.getDiscountValue(),
                coupon.getFirstPurchaseOnly(),
                coupon.getMinOrderCents(),
                coupon.getMaxUses(),
                coupon.getCurrentUses(),
                coupon.getExpiresAt(),
                coupon.getIsActive(),
                coupon.getCreatedAt()
        );
    }
}
