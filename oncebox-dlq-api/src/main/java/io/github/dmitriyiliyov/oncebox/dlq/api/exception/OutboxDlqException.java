package io.github.dmitriyiliyov.oncebox.dlq.api.exception;

public abstract class OutboxDlqException extends RuntimeException {
    protected OutboxDlqException(String message) {
        super(message);
    }
}
