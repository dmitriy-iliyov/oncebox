package io.github.dmitriyiliyov.oncebox.core.outbox;

import java.util.*;

public final class AggregateKeyUtils {

    public static final Set<Class<?>> SUPPORTS_TYPES = Collections.unmodifiableSet(new LinkedHashSet<>(List.of(
            Integer.class,
            Long.class,
            UUID.class,
            String.class
    )));

    private AggregateKeyUtils() { }

    public static boolean supports(Object aggregateKey) {
        Objects.requireNonNull(aggregateKey, "aggregateKey cannot be null");
        return SUPPORTS_TYPES.contains(aggregateKey.getClass());
    }

    public static void throwIfNotSupports(Object aggregateKey) {
        if (!AggregateKeyUtils.supports(aggregateKey)) {
            throw new IllegalArgumentException("aggregateKey of type %s is not supported, expected one of %s".formatted(
                    aggregateKey.getClass().getSimpleName(),
                    AggregateKeyUtils.SUPPORTS_TYPES.stream().map(Class::getSimpleName).toList()
            ));
        }
    }
}
