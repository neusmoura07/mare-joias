package br.com.marejoias.identity.seed;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Garante que o seed de desenvolvimento ({@code db/dev/V3__Insert_Initial_Data.sql})
 * continue permitindo o login do administrador com a senha documentada.
 *
 * <p>O arquivo permanece isolado em {@code db/dev/} conforme o ADR-005; este teste
 * apenas lê o recurso do classpath e valida o hash BCrypt com o mesmo encoder usado
 * pela aplicação.</p>
 */
class DevSeedAdminPasswordTest {

    private static final String DEV_SEED_RESOURCE = "db/dev/V3__Insert_Initial_Data.sql";
    private static final String ADMIN_EMAIL = "admin@marejoias.com";
    private static final String ADMIN_PASSWORD = "senha123";

    private static final Pattern ADMIN_HASH_PATTERN = Pattern.compile(
            "'" + Pattern.quote(ADMIN_EMAIL) + "'\\s*,\\s*'(\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53})'");

    private String loadDevSeed() throws IOException {
        ClassPathResource resource = new ClassPathResource(DEV_SEED_RESOURCE);
        assertTrue(resource.exists(), "O seed de desenvolvimento deve existir em " + DEV_SEED_RESOURCE);

        try (InputStream inputStream = resource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String extractAdminPasswordHash(String sql) {
        Matcher matcher = ADMIN_HASH_PATTERN.matcher(sql);
        assertTrue(matcher.find(), "O seed deve conter um hash BCrypt para " + ADMIN_EMAIL);
        return matcher.group(1);
    }

    @Test
    @DisplayName("O hash do admin em db/dev/V3 deve corresponder à senha senha123")
    void shouldMatchDocumentedAdminPassword() throws IOException {
        String hash = extractAdminPasswordHash(loadDevSeed());

        assertTrue(new BCryptPasswordEncoder().matches(ADMIN_PASSWORD, hash),
                "O hash de " + ADMIN_EMAIL + " em " + DEV_SEED_RESOURCE
                        + " deve validar a senha documentada 'senha123'");
    }

    @Test
    @DisplayName("O hash do admin em db/dev/V3 não deve aceitar senha incorreta")
    void shouldRejectWrongPassword() throws IOException {
        String hash = extractAdminPasswordHash(loadDevSeed());

        assertFalse(new BCryptPasswordEncoder().matches("senha-errada", hash),
                "O hash de " + ADMIN_EMAIL + " não deve validar uma senha diferente de 'senha123'");
    }
}
