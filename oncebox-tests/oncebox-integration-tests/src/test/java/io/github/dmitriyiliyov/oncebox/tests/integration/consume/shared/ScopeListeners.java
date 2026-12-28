package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;

import java.util.List;

/**
 * The listeners of one variant: billing and statistics consume in scopes of their own, billing retry shares the scope
 * of billing.
 */
public record ScopeListeners(
        ConsumerVariant variant,
        ScopeListener billing,
        ScopeListener billingRetry,
        ScopeListener statistics
) {

    private static final String BILLING_SCOPE = "test-billing";
    private static final String STATISTICS_SCOPE = "test-statistics";

    public static ScopeListeners of(ConsumerVariant variant,
                                    IdempotentConsumer consumer,
                                    ConsumerBusinessRepository repository) {
        return new ScopeListeners(
                variant,
                new ScopeListener("billing", BILLING_SCOPE, variant, consumer, repository),
                new ScopeListener("billing-retry", BILLING_SCOPE, variant, consumer, repository),
                new ScopeListener("statistics", STATISTICS_SCOPE, variant, consumer, repository)
        );
    }

    public List<ScopeListener> all() {
        return List.of(billing, billingRetry, statistics);
    }

    /**
     * The listeners of the broadcast destinations, one per scope: two of one scope would race for the same event.
     */
    public List<ScopeListener> broadcast() {
        return List.of(billing, statistics);
    }

    public String broadcastDestination(ConsumeForm form) {
        return variant.of("test.inbox.scope.%s.broadcast".formatted(form.destinationName()));
    }

    /**
     * Every destination the given listener receives from.
     */
    public List<String> destinationsOf(ScopeListener listener, ConsumeForm form) {
        return broadcast().contains(listener)
                ? List.of(listener.destination(form), broadcastDestination(form))
                : List.of(listener.destination(form));
    }
}
