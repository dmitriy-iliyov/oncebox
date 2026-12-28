package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import java.util.Map;
import java.util.UUID;

/**
 * Sends business events close enough together for a batch listener to receive them in one delivery.
 */
@FunctionalInterface
public interface TestEventBatchSender {
    void send(String destination, Map<UUID, UUID> verifyIdsByEventId);
}
