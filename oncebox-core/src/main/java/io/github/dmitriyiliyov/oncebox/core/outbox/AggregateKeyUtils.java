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
        return SUPPORTS_TYPES.contains(aggregateKey.getClass());
    }

    public static void validate(Object aggregateKey) {
        if (!AggregateKeyUtils.supports(aggregateKey)) {
            throw new IllegalArgumentException("aggregateKey of type %s is not supported, expected one of %s".formatted(
                    aggregateKey.getClass().getSimpleName(),
                    AggregateKeyUtils.SUPPORTS_TYPES.stream().map(Class::getSimpleName).toList()
            ));
        }
        if (aggregateKey instanceof String key && key.isBlank()) {
            throw new IllegalArgumentException("aggregateKey cannot be empty or blank");
        }
    }
}
