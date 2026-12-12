package io.github.dmitriyiliyov.oncebox.dlq.api.exception;

public class UnknownDlqStatusException extends BadRequestException {
    public UnknownDlqStatusException(String source) {
        super("Unknown value '%s' of enum DlqStatus".formatted(source));
    }
}
