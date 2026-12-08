package br.com.marejoias.shipping.controller.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ShippingCityCreateDTO(
        @NotBlank(message = "O nome da cidade é obrigatório")
        String cityName,

        @NotBlank(message = "O estado é obrigatório")
        @Size(min = 2, max = 2, message = "O estado deve ter 2 letras (ex: AL)")
        String state,

        @NotNull(message = "O valor do frete é obrigatório")
        @Min(value = 0, message = "O valor do frete não pode ser negativo")
        Integer feeCents
) {}
