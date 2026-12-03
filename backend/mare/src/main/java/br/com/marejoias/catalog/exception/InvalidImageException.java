package br.com.marejoias.catalog.exception;

/**
 * Lançada quando o arquivo enviado para upload de imagem de produto não atende
 * aos requisitos de segurança (tipo, tamanho ou conteúdo real).
 */
public class InvalidImageException extends RuntimeException {

    public InvalidImageException(String message) {
        super(message);
    }

    public InvalidImageException(String message, Throwable cause) {
        super(message, cause);
    }
}
