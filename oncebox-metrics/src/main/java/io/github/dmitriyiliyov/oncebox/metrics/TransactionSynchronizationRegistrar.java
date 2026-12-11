package io.github.dmitriyiliyov.oncebox.metrics;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Defers a metric update until the surrounding transaction commits, so a counter of successful moves does not grow
 * for a move that is then rolled back.
 */
public final class TransactionSynchronizationRegistrar {

    private TransactionSynchronizationRegistrar() { }

    /**
     * Runs {@code work} after the current transaction commits, or at once if no transaction synchronization is
     * active. On rollback {@code work} is not run.
     *
     * @param work the update to run.
     */
    public static void registerOrExecute(Runnable work) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    work.run();
                }
            });
        } else {
            work.run();
        }
    }
}
