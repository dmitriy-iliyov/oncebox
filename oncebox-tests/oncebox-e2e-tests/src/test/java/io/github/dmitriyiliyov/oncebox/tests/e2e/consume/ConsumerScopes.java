package io.github.dmitriyiliyov.oncebox.tests.e2e.consume;

/**
 * Scopes the listeners consume in; a Kafka listener also uses its scope as the consumer group.
 */
public final class ConsumerScopes {

    // Every listener outside the fan-out
    public static final String DEFAULT = "e2e-consumer-group";

    // Each of them receives its own copy of every FAN_OUT_EVENT
    public static final String FAN_OUT_FIRST = "e2e-fan-out-first";
    public static final String FAN_OUT_SECOND = "e2e-fan-out-second";
    public static final String FAN_OUT_AT_MOST_ONCE = "e2e-fan-out-at-most-once";

    private ConsumerScopes() {}
}
