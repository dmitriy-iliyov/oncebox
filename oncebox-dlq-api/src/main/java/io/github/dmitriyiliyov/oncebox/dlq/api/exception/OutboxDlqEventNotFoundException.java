package io.github.dmitriyiliyov.oncebox.dlq.api.exception;

import java.util.UUID;

public class OutboxDlqEventNotFoundException extends NotFoundException {
    public OutboxDlqEventNotFoundException(UUID id) {
        super("No OutboxDlqEvent found with id=%s".formatted(id));
    }
}
