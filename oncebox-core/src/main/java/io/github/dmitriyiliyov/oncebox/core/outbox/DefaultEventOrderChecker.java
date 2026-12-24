package io.github.dmitriyiliyov.oncebox.core.outbox;

import java.util.List;
import java.util.Objects;

public class DefaultEventOrderChecker implements EventOrderChecker {

    @Override
    public boolean isOrdered(Object event) {
        return event instanceof OrderedEvent;
    }

    @Override
    public boolean consistsOfOrdered(List<?> events) {
        Objects.requireNonNull(events, "events cannot be null");
        if (events.isEmpty()) return false;
        for (Object event : events) {
            Objects.requireNonNull(event, "event cannot be null");
            if (!(event instanceof OrderedEvent)) {
                return false;
            }
        }
        return true;
    }
}
