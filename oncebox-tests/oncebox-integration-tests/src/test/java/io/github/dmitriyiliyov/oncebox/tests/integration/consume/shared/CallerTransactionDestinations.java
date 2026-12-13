package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import java.util.Arrays;
import java.util.List;

/**
 * Base names of the queues and topics of the caller transaction cases, one per consumer and overload.
 */
public final class CallerTransactionDestinations {

    public static final String TRANSACTIONAL = "test.inbox.caller-transaction.transactional";
    public static final String TRANSACTIONAL_ID = "test.inbox.caller-transaction.transactional.id";
    public static final String NON_TRANSACTIONAL = "test.inbox.caller-transaction.non-transactional";
    public static final String NON_TRANSACTIONAL_ID = "test.inbox.caller-transaction.non-transactional.id";

    private CallerTransactionDestinations() {}

    public static List<String> allNames() {
        List<String> baseNames = List.of(TRANSACTIONAL, TRANSACTIONAL_ID, NON_TRANSACTIONAL, NON_TRANSACTIONAL_ID);
        return Arrays.stream(ConsumerVariant.values())
                .flatMap(variant -> baseNames.stream().map(variant::of))
                .toList();
    }
}
