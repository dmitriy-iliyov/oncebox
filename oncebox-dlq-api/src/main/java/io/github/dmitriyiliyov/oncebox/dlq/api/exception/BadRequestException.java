package io.github.dmitriyiliyov.oncebox.dlq.api.exception;

public abstract class BadRequestException extends OutboxDlqException {
    protected BadRequestException(String message) {
        super(message);
    }
}
