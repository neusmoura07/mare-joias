package br.com.marejoias.customer.controller.dto;

import java.util.UUID;

/**
 * Representação pública de um endereço do cliente autenticado.
 * Expõe apenas os campos necessários para exibição, sem entidade JPA nem dados sensíveis.
 */
public record AddressResponseDTO(UUID id, String zipCode, String street) {
}
