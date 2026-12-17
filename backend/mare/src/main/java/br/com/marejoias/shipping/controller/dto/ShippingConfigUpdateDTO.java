package br.com.marejoias.shipping.controller.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ShippingConfigUpdateDTO(
        @NotNull(message = "é obrigatório")
        Boolean freeShippingEnabled,

        @NotNull(message = "é obrigatório")
        @Min(value = 0, message = "não pode ser negativo")
        Integer freeShippingMinCents
) {}
