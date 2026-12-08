package br.com.marejoias.catalog.controller.dto;

import jakarta.validation.constraints.NotBlank;

public record HeroConfigUpdateDTO(
        @NotBlank(message = "O rótulo da coleção é obrigatório")
        String collectionLabel,

        @NotBlank(message = "O título é obrigatório")
        String title,

        @NotBlank(message = "O subtítulo é obrigatório")
        String subtitle,

        String imageUrl
) {}
