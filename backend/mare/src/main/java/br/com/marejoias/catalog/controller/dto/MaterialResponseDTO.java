package br.com.marejoias.catalog.controller.dto;

import br.com.marejoias.catalog.domain.entity.Material;

import java.util.UUID;

public record MaterialResponseDTO(
        UUID id,
        String name,
        String slug,
        Boolean isActive
) {
    public static MaterialResponseDTO from(Material material) {
        return new MaterialResponseDTO(
                material.getId(),
                material.getName(),
                material.getSlug(),
                material.getIsActive()
        );
    }
}
