package br.com.marejoias.catalog.controller.dto;

import br.com.marejoias.catalog.domain.entity.Product;

import java.util.UUID;

public record ProductSummaryDTO(
        UUID id,
        String sku,
        String name,
        String slug,
        String description,
        String material,
        Integer priceCents,
        String imageUrl,
        Integer stockQuantity,
        Boolean isActive,
        Boolean isFeatured,
        String categoryName,
        String categorySlug
) {
    public static ProductSummaryDTO from(Product product) {
        var category = product.getCategory();
        var materialRef = product.getMaterialRef();
        String displayMaterial = materialRef != null ? materialRef.getName() : product.getMaterial();
        return new ProductSummaryDTO(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getSlug(),
                product.getDescription(),
                displayMaterial,
                product.getPriceCents(),
                product.getImageUrl(),
                product.getStockQuantity(),
                product.getIsActive(),
                product.getIsFeatured(),
                category != null ? category.getName() : null,
                category != null ? category.getSlug() : null
        );
    }
}
