package br.com.marejoias.catalog.controller.dto;

import java.util.List;
import java.util.UUID;

public record ProductDetailDTO(
        UUID id,
        String sku,
        String name,
        String slug,
        String description,
        String material,
        UUID materialId,
        Integer priceCents,
        String imageUrl,
        Integer stockQuantity,
        Boolean isActive,
        Boolean isFeatured,
        UUID categoryId,
        String categoryName,
        String categorySlug,
        List<ProductSizeDTO> sizes,
        List<ProductImageDTO> images
) {
    public ProductDetailDTO(
            UUID id,
            String sku,
            String name,
            String slug,
            String description,
            String material,
            UUID materialId,
            Integer priceCents,
            String imageUrl,
            Integer stockQuantity,
            Boolean isActive,
            Boolean isFeatured,
            UUID categoryId,
            String categoryName,
            String categorySlug,
            List<ProductSizeDTO> sizes
    ) {
        this(id, sku, name, slug, description, material, materialId, priceCents, imageUrl,
                stockQuantity, isActive, isFeatured, categoryId, categoryName, categorySlug, sizes, List.of());
    }
}
