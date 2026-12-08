package br.com.marejoias.shipping.controller.dto;

public record ShippingQuoteDTO(
        String zipCode,
        String cityName,
        String state,
        boolean available,
        Integer feeCents,
        String message
) {}
