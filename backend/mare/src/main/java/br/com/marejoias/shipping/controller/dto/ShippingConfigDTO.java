package br.com.marejoias.shipping.controller.dto;

import br.com.marejoias.shipping.domain.entity.ShippingConfig;

public record ShippingConfigDTO(
        boolean freeShippingEnabled,
        int freeShippingMinCents
) {
    public static ShippingConfigDTO from(ShippingConfig config) {
        return new ShippingConfigDTO(
                Boolean.TRUE.equals(config.getFreeShippingEnabled()),
                config.getFreeShippingMinCents() != null ? config.getFreeShippingMinCents() : 0
        );
    }
}
