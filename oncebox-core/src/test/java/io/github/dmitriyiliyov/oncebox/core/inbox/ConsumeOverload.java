package io.github.dmitriyiliyov.oncebox.core.inbox;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Every form of {@link IdempotentConsumer#consume}, called with a given scope and otherwise valid arguments.
 */
enum ConsumeOverload {

    EVENT_ID("consume(UUID, Runnable)", (consumer, scope, userCode) ->
            consumer.consume(scope, eventId(), userCode)),
    MESSAGE("consume(T, EventIdExtractor, Consumer)", (consumer, scope, userCode) ->
            consumer.consume(scope, "message", extractor(userCode), message -> userCode.run())),
    // the batches are empty: the scope has to be checked before an empty batch is returned from
    EVENT_IDS("consume(Set, Consumer)", (consumer, scope, userCode) ->
            consumer.consume(scope, Set.of(), ids -> userCode.run())),
    MESSAGES("consume(List, EventIdExtractor, Consumer)", (consumer, scope, userCode) ->
            consumer.consume(scope, List.<String>of(), extractor(userCode), batch -> userCode.run()));

    private final String signature;
    private final ScopedCall call;

    ConsumeOverload(String signature, ScopedCall call) {
        this.signature = signature;
        this.call = call;
    }

    /**
     * @param userCode run by the operation and by the id extractor alike
     */
    void consume(IdempotentConsumer consumer, String scope, Runnable userCode) {
        call.consume(consumer, scope, userCode);
    }

    @Override
    public String toString() {
        return signature;
    }

    private static UUID eventId() {
        return UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    }

    private static EventIdExtractor<String> extractor(Runnable userCode) {
        return message -> {
            userCode.run();
            return eventId();
        };
    }

    @FunctionalInterface
    private interface ScopedCall {
        void consume(IdempotentConsumer consumer, String scope, Runnable userCode);
    }
}
