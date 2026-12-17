package br.com.marejoias.catalog.controller.dto;

import java.util.UUID;

public record ProductSizeDTO(UUID id, String sizeName, Integer stockQuantity, String color) {
    public ProductSizeDTO(UUID id, String sizeName, Integer stockQuantity) {
        this(id, sizeName, stockQuantity, null);
    }
}
