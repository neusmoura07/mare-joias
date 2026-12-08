package br.com.marejoias.shipping.controller.dto;

import br.com.marejoias.shipping.domain.entity.ShippingCity;

import java.util.UUID;

public record ShippingCityDTO(
        UUID id,
        String cityName,
        String state,
        Integer feeCents,
        Boolean isActive
) {
    public static ShippingCityDTO from(ShippingCity shippingCity) {
        return new ShippingCityDTO(
                shippingCity.getId(),
                shippingCity.getCityName(),
                shippingCity.getState(),
                shippingCity.getFeeCents(),
                shippingCity.getIsActive()
        );
    }
}
