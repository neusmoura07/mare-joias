package br.com.marejoias.catalog.exception;

public class DuplicateMaterialNameException extends RuntimeException {
    public DuplicateMaterialNameException() {
        super("Nome de material já está em uso");
    }
}
