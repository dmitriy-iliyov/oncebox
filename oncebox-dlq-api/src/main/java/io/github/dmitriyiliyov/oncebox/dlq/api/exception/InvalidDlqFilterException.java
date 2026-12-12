package io.github.dmitriyiliyov.oncebox.dlq.api.exception;

public class InvalidDlqFilterException extends BadRequestException {
    public InvalidDlqFilterException(String message) {
        super(message);
    }
}
