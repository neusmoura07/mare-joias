package br.com.marejoias.identity.security;

import br.com.marejoias.identity.service.CpfProtectionService;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

/**
 * Converte o CPF de forma transparente entre a entidade (texto claro, apenas
 * em memória) e a base de dados (AES-256-GCM com prefixo {@code v1:}).
 *
 * <p>Valores legados gravados em texto claro continuam legíveis; novas
 * gravações passam sempre pela cifragem.</p>
 */
@Converter
@Component
public class CpfCryptoConverter implements AttributeConverter<String, String> {

    private final CpfProtectionService cpfProtectionService;

    public CpfCryptoConverter(CpfProtectionService cpfProtectionService) {
        this.cpfProtectionService = cpfProtectionService;
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null || attribute.isBlank()) {
            return null;
        }
        return cpfProtectionService.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return null;
        }
        if (!cpfProtectionService.isProtected(dbData)) {
            // Compatibilidade de leitura com dados legados em texto claro.
            return dbData;
        }
        return cpfProtectionService.decrypt(dbData);
    }
}
