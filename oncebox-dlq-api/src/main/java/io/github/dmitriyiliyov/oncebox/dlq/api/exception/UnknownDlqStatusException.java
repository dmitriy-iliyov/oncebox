package io.github.dmitriyiliyov.oncebox.dlq.api.exception;

public class UnknownDlqStatusException extends BadRequestException {
    public UnknownDlqStatusException(String source) {
        super("Unknown DLQ status '%s'".formatted(source));
    }
}
