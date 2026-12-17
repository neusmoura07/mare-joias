package br.com.marejoias.catalog.controller.dto;

import br.com.marejoias.catalog.domain.entity.ProductImage;

import java.util.UUID;

public record ProductImageDTO(
        UUID id,
        String imageUrl,
        Integer displayOrder
) {
    public static ProductImageDTO from(ProductImage image) {
        return new ProductImageDTO(
                image.getId(),
                image.getImageUrl(),
                image.getDisplayOrder()
        );
    }
}
