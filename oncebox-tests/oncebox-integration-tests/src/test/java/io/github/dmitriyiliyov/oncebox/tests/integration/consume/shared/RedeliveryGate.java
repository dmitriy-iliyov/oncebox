package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Stops the redelivery of an event in the listener, before any transaction is open, so that a test can look at what
 * the rolled back delivery left behind. Brokers redeliver at once, there is no other moment to look.
 */
public class RedeliveryGate {

    private static final long MAX_HOLD_SECONDS = 30;

    private final Map<UUID, Integer> deliveries = new ConcurrentHashMap<>();
    private final Map<UUID, CountDownLatch> held = new ConcurrentHashMap<>();

    public void hold(UUID eventId) {
        held.put(eventId, new CountDownLatch(1));
    }

    public void release(UUID eventId) {
        held.get(eventId).countDown();
    }

    public int deliveriesOf(UUID eventId) {
        return deliveries.getOrDefault(eventId, 0);
    }

    /**
     * Called by a listener first thing on every delivery.
     */
    public void pass(UUID eventId) {
        int delivery = deliveries.merge(eventId, 1, Integer::sum);
        CountDownLatch latch = held.get(eventId);
        if (delivery == 1 || latch == null) {
            return;
        }
        try {
            if (!latch.await(MAX_HOLD_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Redelivery of %s was never released".formatted(eventId));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while holding the redelivery of %s".formatted(eventId), e);
        }
    }
}
