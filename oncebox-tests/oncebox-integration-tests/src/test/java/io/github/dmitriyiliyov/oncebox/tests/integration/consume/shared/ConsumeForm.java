package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

/**
 * The overload of the consumer a listener calls, with the {@link ScopeListener} method that calls it.
 */
public enum ConsumeForm {

    MESSAGE("message", "listenMessage", false),
    ID("id", "listenId", false),
    MESSAGES("messages", "listenMessages", true),
    IDS("ids", "listenIds", true);

    private final String destinationName;
    private final String listenerMethod;
    private final boolean batch;

    ConsumeForm(String destinationName, String listenerMethod, boolean batch) {
        this.destinationName = destinationName;
        this.listenerMethod = listenerMethod;
        this.batch = batch;
    }

    public String destinationName() {
        return destinationName;
    }

    public String listenerMethod() {
        return listenerMethod;
    }

    public boolean isBatch() {
        return batch;
    }
}
