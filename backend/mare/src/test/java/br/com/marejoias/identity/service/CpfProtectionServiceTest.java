package br.com.marejoias.identity.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CpfProtectionServiceTest {

    private static final String MASTER_KEY = "test-cpf-encryption-key-mare-joias-123456";
    private static final String CPF = "12345678900";

    private final CpfProtectionService service = new CpfProtectionService(MASTER_KEY);

    @Test
    @DisplayName("Deve cifrar o CPF com AES-256-GCM no formato v1: e não expor texto claro")
    void shouldEncryptCpfWithVersionedPrefix() {
        String protectedCpf = service.encrypt(CPF);

        assertTrue(protectedCpf.startsWith("v1:"));
        assertNotEquals(CPF, protectedCpf);
        assertFalse(protectedCpf.contains(CPF));
        assertTrue(service.isProtected(protectedCpf));
    }

    @Test
    @DisplayName("Deve usar IV aleatório, gerando payloads distintos para o mesmo CPF")
    void shouldUseDistinctRandomIvsForTheSameCpf() {
        Set<String> payloads = new HashSet<>();
        for (int i = 0; i < 25; i++) {
            payloads.add(service.encrypt(CPF));
        }

        assertEquals(25, payloads.size(), "Cada cifragem deve usar um IV aleatório distinto");
        payloads.forEach(payload -> assertEquals(CPF, service.decrypt(payload)));
    }

    @Test
    @DisplayName("Deve descriptografar fielmente o CPF, normalizando a formatação")
    void shouldDecryptToOriginalNormalizedCpf() {
        String protectedCpf = service.encrypt("123.456.789-00");

        assertEquals(CPF, service.decrypt(protectedCpf));
    }

    @Test
    @DisplayName("Deve rejeitar payload adulterado (falha de integridade da tag GCM)")
    void shouldRejectTamperedPayload() {
        String protectedCpf = service.encrypt(CPF);
        byte[] payload = Base64.getDecoder().decode(protectedCpf.substring("v1:".length()));
        payload[payload.length - 1] ^= 0x01;
        String tampered = "v1:" + Base64.getEncoder().encodeToString(payload);

        assertThrows(IllegalArgumentException.class, () -> service.decrypt(tampered));
    }

    @Test
    @DisplayName("Deve rejeitar payload sem o prefixo de versão v1:")
    void shouldRejectPayloadWithoutVersionPrefix() {
        assertThrows(IllegalArgumentException.class, () -> service.decrypt(CPF));
        assertThrows(IllegalArgumentException.class, () -> service.decrypt(""));
        assertThrows(IllegalArgumentException.class, () -> service.decrypt(null));
    }

    @Test
    @DisplayName("Deve gerar blind index determinístico com normalização")
    void shouldGenerateDeterministicBlindIndexWithNormalization() {
        String formatted = service.blindIndex("123.456.789-00");
        String plain = service.blindIndex("12345678900");

        assertEquals(plain, formatted);
        assertEquals(64, plain.length());
        assertTrue(plain.matches("[0-9a-f]{64}"));
    }

    @Test
    @DisplayName("Deve gerar blind indexes distintos para CPFs distintos")
    void shouldGenerateDifferentBlindIndexesForDifferentCpfs() {
        assertNotEquals(service.blindIndex("12345678900"), service.blindIndex("98765432100"));
    }

    @Test
    @DisplayName("Não deve confundir a chave de cifragem com a chave do blind index")
    void shouldDeriveIndependentKeys() {
        String protectedCpf = service.encrypt(CPF);

        assertNotEquals(protectedCpf, service.blindIndex(CPF));
        assertNotEquals(service.blindIndex(CPF), protectedCpf.substring("v1:".length()));
    }

    @Test
    @DisplayName("Deve recusar chave mestra vazia ou curta (fail-fast)")
    void shouldRejectWeakMasterKey() {
        assertThrows(IllegalStateException.class, () -> new CpfProtectionService(""));
        assertThrows(IllegalStateException.class, () -> new CpfProtectionService("   "));
        assertThrows(IllegalStateException.class, () -> new CpfProtectionService("chave-curta"));
        assertThrows(IllegalStateException.class, () -> new CpfProtectionService(null));
    }

    @Test
    @DisplayName("Deve mascarar o CPF para uso seguro em logs (LGPD)")
    void shouldMaskCpfForLogs() {
        String masked = service.maskCpf("123.456.789-00");

        assertEquals("***.***.***-00", masked);
        assertFalse(masked.contains("123456789"));
    }

    @Test
    @DisplayName("Deve normalizar CPF removendo caracteres não numéricos e tratar nulos")
    void shouldNormalizeCpf() {
        assertEquals(CPF, service.normalize("123.456.789-00"));
        assertEquals(CPF, service.normalize(" 123 456 789 00 "));
        assertNull(service.normalize(null));
        assertNull(service.normalize("abc"));
        assertTrue(service.isValidCpf("123.456.789-00"));
        assertFalse(service.isValidCpf("123"));
    }
}
