package io.github.dmitriyiliyov.oncebox.tests.e2e.consume;

import io.github.dmitriyiliyov.oncebox.tests.e2e.repository.TestOutboxRepository;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The business operation of the consumers, counting what reached the listener and what reached the operation, so
 * that a test sees how many deliveries the idempotent consumer skipped: deliveries minus runs.
 * Both are counted per scope, since one event may reach several consumers.
 * <p>
 * An event marked with {@link #failFirstRunOf(String, UUID)} has its first run in that scope write the business row
 * and then throw, the way an operation fails halfway; the listener rethrows and the broker delivers the event again.
 */
public class RecordingBusinessOperation {

    private final TestOutboxRepository repository;
    private final Map<ScopedEvent, AtomicInteger> deliveries = new ConcurrentHashMap<>();
    private final Map<ScopedEvent, AtomicInteger> runs = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> recordKeys = new ConcurrentHashMap<>();
    private final Set<ScopedEvent> failingFirstRun = ConcurrentHashMap.newKeySet();

    public RecordingBusinessOperation(TestOutboxRepository repository) {
        this.repository = repository;
    }

    public void recordDelivery(String scope, UUID verifyId) {
        deliveries.computeIfAbsent(new ScopedEvent(scope, verifyId), id -> new AtomicInteger()).incrementAndGet();
    }

    /**
     * Remembers the key the record of a delivery arrived with, {@code null} for a record without one.
     */
    public void recordKey(UUID verifyId, String key) {
        recordKeys.computeIfAbsent(verifyId, id -> new CopyOnWriteArrayList<>()).add(key);
    }

    public void run(String scope, UUID verifyId) {
        runs.computeIfAbsent(new ScopedEvent(scope, verifyId), id -> new AtomicInteger()).incrementAndGet();
        repository.saveConsumedBusiness(verifyId);
        if (failingFirstRun.remove(new ScopedEvent(scope, verifyId))) {
            throw new IllegalStateException(
                    "Simulated failure of the first run for scope=%s, verifyId=%s".formatted(scope, verifyId)
            );
        }
    }

    public void failFirstRunOf(String scope, UUID verifyId) {
        failingFirstRun.add(new ScopedEvent(scope, verifyId));
    }

    public int deliveries(String scope, UUID verifyId) {
        AtomicInteger count = deliveries.get(new ScopedEvent(scope, verifyId));
        return count == null ? 0 : count.get();
    }

    public int deliveries() {
        return deliveries.values().stream().mapToInt(AtomicInteger::get).sum();
    }

    public List<String> recordKeys(UUID verifyId) {
        return recordKeys.getOrDefault(verifyId, List.of());
    }

    public int runs(String scope, UUID verifyId) {
        AtomicInteger count = runs.get(new ScopedEvent(scope, verifyId));
        return count == null ? 0 : count.get();
    }

    public int runs() {
        return runs.values().stream().mapToInt(AtomicInteger::get).sum();
    }

    public void clear() {
        deliveries.clear();
        runs.clear();
        recordKeys.clear();
        failingFirstRun.clear();
    }

    private record ScopedEvent(String scope, UUID verifyId) {}
}
