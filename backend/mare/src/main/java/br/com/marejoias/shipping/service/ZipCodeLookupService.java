package br.com.marejoias.shipping.service;

import java.util.Optional;

/**
 * Consulta de endereço por CEP. Implementações podem usar serviço externo,
 * mas devem sempre devolver o nome da cidade sem sigla/acentos normalizados
 * apenas quando o CEP for válido e encontrado.
 */
public interface ZipCodeLookupService {

    /**
     * @param zipCode CEP contendo apenas os 8 dígitos
     * @return cidade/UF quando encontrado; vazio quando o CEP não existir ou
     *         a consulta externa falhar
     */
    Optional<ZipCodeAddress> lookup(String zipCode);
}
