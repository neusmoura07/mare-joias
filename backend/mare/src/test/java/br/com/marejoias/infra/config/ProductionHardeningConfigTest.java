package br.com.marejoias.infra.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionHardeningConfigTest {

    private static final List<String> SENSITIVE_KEYS = List.of(
            "api.security.token.secret",
            "api.security.cpf.encryption-key",
            "mercadopago.webhook-secret",
            "mercadopago.access-token",
            "cloudinary.url",
            "spring.datasource.password",
            "api.cors.allowed-origins"
    );

    private Map<String, Object> load(String resource) throws Exception {
        YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
        List<PropertySource<?>> sources = loader.load(resource, new ClassPathResource(resource));

        Map<String, Object> properties = new HashMap<>();
        for (PropertySource<?> source : sources) {
            if (source.getSource() instanceof Map<?, ?> map) {
                map.forEach((key, value) -> properties.put(String.valueOf(key), value));
            }
        }
        return properties;
    }

    private String value(Map<String, Object> properties, String key) {
        Object value = properties.get(key);
        assertNotNull(value, "Propriedade obrigatória ausente: " + key);
        return String.valueOf(value);
    }

    @Test
    void shouldKeepDevSeedOutOfTheProductionMigrationFolder() {
        assertFalse(new ClassPathResource("db/migration/V3__Insert_Initial_Data.sql").exists(),
                "V3__Insert_Initial_Data.sql não deve existir em db/migration");
        assertTrue(new ClassPathResource("db/dev/V3__Insert_Initial_Data.sql").exists(),
                "V3__Insert_Initial_Data.sql deve existir em db/dev");
    }

    @Test
    void shouldHardenBaseAndProdProfiles() throws Exception {
        assertHardenedProfile(load("application.yml"), "application.yml");
        assertHardenedProfile(load("application-prod.yml"), "application-prod.yml");
    }

    private void assertHardenedProfile(Map<String, Object> properties, String resource) {
        assertEquals("classpath:db/migration", value(properties, "spring.flyway.locations"),
                resource + " deve usar apenas db/migration");
        assertEquals("false", value(properties, "spring.jpa.show-sql"),
                resource + " deve desativar show-sql");
        assertEquals("never", value(properties, "server.error.include-message"),
                resource + " deve ocultar mensagens de erro");
        assertEquals("never", value(properties, "server.error.include-binding-errors"),
                resource + " deve ocultar erros de binding");
    }

    @Test
    void shouldNotExposeHardcodedSecretsOrInsecureFallbacksInBaseConfig() throws Exception {
        Map<String, Object> base = load("application.yml");

        for (String key : SENSITIVE_KEYS) {
            assertPlaceholderWithoutFallback(value(base, key), key);
        }
    }

    @Test
    void shouldNotExposeHardcodedSecretsOrInsecureFallbacksInProdConfig() throws Exception {
        Map<String, Object> prod = load("application-prod.yml");

        for (String key : SENSITIVE_KEYS) {
            Object raw = prod.get(key);
            if (raw != null) {
                assertPlaceholderWithoutFallback(String.valueOf(raw), key);
            }
        }
    }

    private void assertPlaceholderWithoutFallback(String propertyValue, String key) {
        assertTrue(propertyValue.startsWith("${") && propertyValue.endsWith("}"),
                key + " deve usar um placeholder de ambiente, mas foi: " + propertyValue);
        assertFalse(propertyValue.contains(":"),
                key + " não deve ter fallback hardcoded, mas foi: " + propertyValue);
    }

    @Test
    void shouldRequireCpfEncryptionKeyWithoutHardcodedFallback() throws Exception {
        Map<String, Object> base = load("application.yml");

        assertEquals("${CPF_ENCRYPTION_KEY}", value(base, "api.security.cpf.encryption-key"),
                "application.yml deve exigir CPF_ENCRYPTION_KEY sem fallback hardcoded");
    }

    @Test
    void shouldAllowDevProfileToRunDevSeedMigrations() throws Exception {
        Map<String, Object> dev = load("application-dev.yml");

        assertTrue(value(dev, "spring.flyway.locations").contains("classpath:db/dev"),
                "application-dev.yml deve incluir classpath:db/dev");

        assertEquals("true", value(dev, "spring.flyway.baseline-on-migrate"),
                "application-dev.yml deve permitir baseline-on-migrate");
    }
}
