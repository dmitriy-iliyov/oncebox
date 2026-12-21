package io.github.dmitriyiliyov.oncebox.core.outbox;

import java.util.List;

/**
 * Decides whether a payload carries its own aggregate key and is therefore published as ordered.
 * <p>
 * The publisher reads the key of a payload this checker accepts through {@link OrderedEvent}.
 */
public interface EventOrderChecker {

    /**
     * @param event the event payload.
     * @return      {@code true} if the payload is an {@link OrderedEvent}.
     */
    boolean isOrdered(Object event);

    /**
     * @param events a non-empty list of event payloads.
     * @return       {@code true} if the list is published as a list of {@link OrderedEvent}s.
     */
    boolean consistsOfOrdered(List<?> events);
}
