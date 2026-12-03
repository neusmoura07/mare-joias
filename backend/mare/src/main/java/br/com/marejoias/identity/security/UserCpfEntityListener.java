package br.com.marejoias.identity.security;

import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.service.CpfProtectionService;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import org.springframework.stereotype.Component;

/**
 * Normaliza o CPF e preenche o blind index ({@code cpf_hash}) antes de
 * persistir/atualizar um {@link User}. Quando o CPF é nulo (por exemplo, o
 * administrador criado pela V3), o blind index também permanece nulo.
 */
@Component
public class UserCpfEntityListener {

    private final CpfProtectionService cpfProtectionService;

    public UserCpfEntityListener(CpfProtectionService cpfProtectionService) {
        this.cpfProtectionService = cpfProtectionService;
    }

    @PrePersist
    @PreUpdate
    public void normalizeAndHashCpf(User user) {
        if (user == null) {
            return;
        }

        String normalized = cpfProtectionService.normalize(user.getCpf());
        if (normalized == null) {
            user.setCpf(null);
            user.setCpfHash(null);
            return;
        }

        user.setCpf(normalized);
        user.setCpfHash(cpfProtectionService.blindIndex(normalized));
    }
}
