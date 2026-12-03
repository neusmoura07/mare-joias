package br.com.marejoias.identity.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Serviço responsável por proteger o CPF em conformidade com a LGPD.
 *
 * <p>Deriva duas chaves independentes de 256 bits a partir da chave mestra
 * ({@code api.security.cpf.encryption-key}) usando HMAC-SHA256 com separação de
 * domínio:</p>
 * <ul>
 *   <li>chave de cifragem AES-256-GCM (IV aleatório de 12 bytes por operação);</li>
 *   <li>chave de blind index (HMAC-SHA256 determinístico em hexadecimal).</li>
 * </ul>
 */
@Service
public class CpfProtectionService {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String PAYLOAD_PREFIX = "v1:";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final int MIN_MASTER_KEY_LENGTH = 16;

    private static final String ENCRYPTION_KEY_DOMAIN = "marejoias:cpf:aes-256-gcm";
    private static final String BLIND_INDEX_KEY_DOMAIN = "marejoias:cpf:blind-index";

    private static final HexFormat HEX = HexFormat.of();

    private final SecretKeySpec encryptionKey;
    private final SecretKeySpec blindIndexKey;
    private final SecureRandom secureRandom;

    public CpfProtectionService(@Value("${api.security.cpf.encryption-key}") String masterKey) {
        byte[] encryptionKeyBytes = deriveKey(masterKey, ENCRYPTION_KEY_DOMAIN);
        byte[] blindIndexKeyBytes = deriveKey(masterKey, BLIND_INDEX_KEY_DOMAIN);

        this.encryptionKey = new SecretKeySpec(encryptionKeyBytes, "AES");
        this.blindIndexKey = new SecretKeySpec(blindIndexKeyBytes, HMAC_ALGORITHM);
        this.secureRandom = new SecureRandom();
    }

    private static byte[] deriveKey(String masterKey, String domain) {
        if (masterKey == null || masterKey.isBlank()) {
            throw new IllegalStateException(
                    "api.security.cpf.encryption-key é obrigatória e não pode ser vazia.");
        }
        if (masterKey.trim().length() < MIN_MASTER_KEY_LENGTH) {
            throw new IllegalStateException(
                    "api.security.cpf.encryption-key deve ter no mínimo " + MIN_MASTER_KEY_LENGTH + " caracteres.");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(masterKey.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return mac.doFinal(domain.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível derivar a chave de proteção do CPF.", e);
        }
    }

    /**
     * Remove qualquer formatação (pontos, hífen, espaços) e devolve apenas os
     * dígitos do CPF. Retorna {@code null} quando não há dígitos.
     */
    public String normalize(String cpf) {
        if (cpf == null) {
            return null;
        }
        String digits = cpf.replaceAll("\\D", "");
        return digits.isEmpty() ? null : digits;
    }

    /**
     * Verifica se o CPF informado é um identificador de 11 dígitos.
     */
    public boolean isValidCpf(String cpf) {
        String normalized = normalize(cpf);
        return normalized != null && normalized.length() == 11;
    }

    /**
     * Cifra o CPF com AES-256-GCM, usando IV aleatório de 12 bytes e tag de
     * autenticação de 128 bits. O payload retornado tem o formato
     * {@code v1:<base64(iv + ciphertext + tag)>}.
     */
    public String encrypt(String cpf) {
        String normalized = normalize(cpf);
        if (normalized == null) {
            throw new IllegalArgumentException("CPF não pode ser nulo ou vazio para cifragem.");
        }
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] cipherText = cipher.doFinal(normalized.getBytes(StandardCharsets.UTF_8));

            byte[] payload = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(cipherText, 0, payload, iv.length, cipherText.length);

            return PAYLOAD_PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível cifrar o CPF.", e);
        }
    }

    /**
     * Descriptografa um payload produzido por {@link #encrypt(String)},
     * validando o prefixo de versão e a integridade da tag GCM.
     *
     * @throws IllegalArgumentException quando o payload é inválido, não possui
     *                                  o prefixo esperado ou foi adulterado
     */
    public String decrypt(String protectedCpf) {
        if (protectedCpf == null || protectedCpf.isBlank()) {
            throw new IllegalArgumentException("CPF protegido não pode ser nulo ou vazio.");
        }
        if (!isProtected(protectedCpf)) {
            throw new IllegalArgumentException("Payload de CPF protegido inválido: prefixo ausente.");
        }
        try {
            byte[] payload = Base64.getDecoder().decode(protectedCpf.substring(PAYLOAD_PREFIX.length()));
            if (payload.length <= IV_LENGTH_BYTES) {
                throw new IllegalArgumentException("Payload de CPF protegido inválido: conteúdo truncado.");
            }

            byte[] iv = Arrays.copyOfRange(payload, 0, IV_LENGTH_BYTES);
            byte[] cipherText = Arrays.copyOfRange(payload, IV_LENGTH_BYTES, payload.length);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));

            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Não foi possível descriptografar o CPF protegido.", e);
        }
    }

    /**
     * Indica se o valor informado está no formato cifrado {@code v1:...}.
     */
    public boolean isProtected(String value) {
        return value != null && value.startsWith(PAYLOAD_PREFIX);
    }

    /**
     * Gera o blind index determinístico do CPF (HMAC-SHA256 em hexadecimal de
     * 64 caracteres), permitindo busca e verificação de unicidade sem expor o
     * CPF em claro e sem depender de um IV fixo.
     */
    public String blindIndex(String cpf) {
        String normalized = normalize(cpf);
        if (normalized == null) {
            throw new IllegalArgumentException("CPF não pode ser nulo ou vazio para gerar o blind index.");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(blindIndexKey);
            return HEX.formatHex(mac.doFinal(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível gerar o blind index do CPF.", e);
        }
    }

    /**
     * Mascara o CPF para uso seguro em logs/mensagens (LGPD), preservando
     * apenas os dois últimos dígitos.
     */
    public String maskCpf(String cpf) {
        String normalized = normalize(cpf);
        if (normalized == null) {
            return null;
        }
        if (normalized.length() == 11) {
            return "***.***.***-" + normalized.substring(9);
        }
        if (normalized.length() <= 2) {
            return "*".repeat(normalized.length());
        }
        return "*".repeat(normalized.length() - 2) + normalized.substring(normalized.length() - 2);
    }
}
