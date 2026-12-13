package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import java.util.UUID;

/**
 * Sends one business event to a queue or topic of the broker under test.
 */
@FunctionalInterface
public interface TestEventSender {
    void send(String destination, UUID eventId, UUID verifyId);
}
