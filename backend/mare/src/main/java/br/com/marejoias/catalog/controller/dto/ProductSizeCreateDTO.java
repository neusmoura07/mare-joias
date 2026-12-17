package br.com.marejoias.catalog.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ProductSizeCreateDTO(
        @NotBlank(message = "O nome do tamanho é obrigatório")
        String sizeName,

        @NotNull(message = "A quantidade em estoque é obrigatória")
        @PositiveOrZero(message = "A quantidade em estoque não pode ser negativa")
        Integer stockQuantity,

        @Size(max = 50, message = "A cor deve ter no máximo 50 caracteres")
        String color
) {
    public ProductSizeCreateDTO {
        color = (color == null || color.isBlank()) ? null : color.trim();
    }

    public ProductSizeCreateDTO(String sizeName, Integer stockQuantity) {
        this(sizeName, stockQuantity, null);
    }
}
