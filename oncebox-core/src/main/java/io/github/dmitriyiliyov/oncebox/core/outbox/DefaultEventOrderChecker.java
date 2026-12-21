package io.github.dmitriyiliyov.oncebox.core.outbox;

import java.util.List;

public class DefaultEventOrderChecker implements EventOrderChecker {

    @Override
    public boolean isOrdered(Object event) {
        return event instanceof OrderedEvent;
    }

    @Override
    public boolean consistsOfOrdered(List<?> events) {
        return events.getFirst() instanceof OrderedEvent;
    }
}
