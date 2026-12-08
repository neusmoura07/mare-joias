package br.com.marejoias.catalog.controller.dto;

import br.com.marejoias.catalog.domain.entity.HeroConfig;

public record HeroConfigDTO(
        String collectionLabel,
        String title,
        String subtitle,
        String imageUrl
) {
    public static HeroConfigDTO from(HeroConfig heroConfig) {
        return new HeroConfigDTO(
                heroConfig.getCollectionLabel(),
                heroConfig.getTitle(),
                heroConfig.getSubtitle(),
                heroConfig.getImageUrl()
        );
    }
}
