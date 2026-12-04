package br.com.marejoias.catalog.controller.dto;

import br.com.marejoias.catalog.domain.entity.Category;

import java.util.UUID;

public record CategoryResponseDTO(
        UUID id,
        String name,
        String slug,
        Boolean isActive
) {
    public static CategoryResponseDTO from(Category category) {
        return new CategoryResponseDTO(
                category.getId(),
                category.getName(),
                category.getSlug(),
                category.getIsActive()
        );
    }
}
