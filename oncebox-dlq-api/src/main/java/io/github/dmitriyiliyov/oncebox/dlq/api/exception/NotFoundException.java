package io.github.dmitriyiliyov.oncebox.dlq.api.exception;

public abstract class NotFoundException extends OutboxDlqException {
    protected NotFoundException(String message) {
        super(message);
    }
}
