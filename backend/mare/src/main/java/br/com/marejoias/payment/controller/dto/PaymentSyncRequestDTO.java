package br.com.marejoias.payment.controller.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentSyncRequestDTO(String paymentId) {}
