package br.com.marejoias.catalog.service;

import br.com.marejoias.catalog.exception.InvalidImageException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;

/**
 * Valida arquivos de imagem de produto antes do upload para o Cloudinary.
 *
 * <p>A validação combina allowlist estrita de {@code Content-Type}, limite de
 * tamanho e verificação dos magic bytes reais do arquivo. SVG é explicitamente
 * recusado por risco de Stored XSS.</p>
 */
@Component
public class ImageUploadValidator {

    public static final long DEFAULT_MAX_IMAGE_SIZE_BYTES = 5_242_880L;
    public static final String EMPTY_FILE_MESSAGE = "Arquivo de imagem vazio ou não informado";
    public static final String SIZE_EXCEEDED_MESSAGE = "Imagem excede o tamanho máximo permitido";
    public static final String UNSUPPORTED_TYPE_MESSAGE = "Tipo de imagem não permitido. Envie JPEG, PNG ou WEBP";
    public static final String CONTENT_MISMATCH_MESSAGE = "Conteúdo da imagem não corresponde ao tipo declarado";
    public static final String UNREADABLE_FILE_MESSAGE = "Não foi possível ler o arquivo de imagem";

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final int HEADER_LENGTH = 12;

    private final long maxImageSizeBytes;

    public ImageUploadValidator(
            @Value("${api.upload.max-image-size-bytes:5242880}") long maxImageSizeBytes) {
        if (maxImageSizeBytes <= 0) {
            throw new IllegalStateException(
                    "api.upload.max-image-size-bytes deve ser um valor positivo.");
        }
        this.maxImageSizeBytes = maxImageSizeBytes;
    }

    /**
     * Valida o arquivo recebido, lançando {@link InvalidImageException} quando
     * qualquer regra de segurança for violada.
     */
    public void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidImageException(EMPTY_FILE_MESSAGE);
        }

        if (file.getSize() > maxImageSizeBytes) {
            throw new InvalidImageException(SIZE_EXCEEDED_MESSAGE);
        }

        String contentType = normalizeContentType(file.getContentType());
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new InvalidImageException(UNSUPPORTED_TYPE_MESSAGE);
        }

        byte[] header = readHeader(file);
        if (!matchesMagicBytes(contentType, header)) {
            throw new InvalidImageException(CONTENT_MISMATCH_MESSAGE);
        }
    }

    private String normalizeContentType(String contentType) {
        if (contentType == null) {
            return null;
        }
        int separator = contentType.indexOf(';');
        String withoutParameters = separator >= 0 ? contentType.substring(0, separator) : contentType;
        String normalized = withoutParameters.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    private byte[] readHeader(MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            return inputStream.readNBytes(HEADER_LENGTH);
        } catch (IOException e) {
            throw new InvalidImageException(UNREADABLE_FILE_MESSAGE, e);
        }
    }

    private boolean matchesMagicBytes(String contentType, byte[] header) {
        return switch (contentType) {
            case "image/jpeg" -> hasBytes(header, 0, 0xFF, 0xD8, 0xFF);
            case "image/png" -> hasBytes(header, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            case "image/webp" -> hasAscii(header, 0, "RIFF") && hasAscii(header, 8, "WEBP");
            default -> false;
        };
    }

    private boolean hasBytes(byte[] header, int offset, int... expected) {
        if (header.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if ((header[offset + i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private boolean hasAscii(byte[] header, int offset, String expected) {
        int[] bytes = expected.chars().toArray();
        return hasBytes(header, offset, bytes);
    }

    public long getMaxImageSizeBytes() {
        return maxImageSizeBytes;
    }
}
