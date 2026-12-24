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
     * @param events a list of event payloads.
     * @return       {@code true} if every element is an {@link OrderedEvent}; {@code false} if an element is not one,
     *               and if the list is empty.
     * @throws NullPointerException if the list is {@code null}, or if a {@code null} element is met before one that is
     *                              not an {@link OrderedEvent}.
     */
    boolean consistsOfOrdered(List<?> events);
}
