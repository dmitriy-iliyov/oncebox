package io.github.dmitriyiliyov.oncebox.starter.inbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class InboxAbsentMappingChecker {

    private static final Logger log = LoggerFactory.getLogger(InboxAbsentMappingChecker.class);

    private InboxAbsentMappingChecker() { }

    public static void check(InboxProperties properties) {
        if (properties.getMappingsOrEmpty().isEmpty()) {
            if (properties.failOnEmptyMappings()) {
                throw new IllegalStateException("""
                        Inbox is configured without 'inbox.mappings': the inbox message converter maps an event \
                        type to the class its payload is read into, so without mappings no event can be converted. \
                        Map every consumed event type in 'inbox.mappings', or define a bean named \
                        'inboxKafkaRecordMessageConverter' or 'inboxRabbitMessageConverter', or set \
                        'inbox.fail-on-empty-mappings=false' if your listeners read raw records and convert \
                        payloads themselves."""
                );
            } else {
                log.warn("""
                        Inbox is configured without 'inbox.mappings' and with 'inbox.fail-on-empty-mappings=false': \
                        an event that reaches the inbox message converter will fail to convert, only listeners \
                        that read raw records will work"""
                );
            }
        }
    }
}
