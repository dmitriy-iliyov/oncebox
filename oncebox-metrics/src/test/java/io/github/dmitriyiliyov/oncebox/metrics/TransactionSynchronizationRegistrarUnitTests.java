package io.github.dmitriyiliyov.oncebox.metrics;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionSynchronizationRegistrarUnitTests {

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("UT registerOrExecute() when no synchronization is active should run the work at once")
    void registerOrExecute_whenNoSynchronizationIsActive_shouldRunWorkAtOnce() {
        // given
        AtomicInteger runs = new AtomicInteger();

        // when
        TransactionSynchronizationRegistrar.registerOrExecute(runs::incrementAndGet);

        // then
        assertThat(runs.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT registerOrExecute() when synchronization is active should run the work only after commit")
    void registerOrExecute_whenSynchronizationIsActive_shouldRunWorkOnlyAfterCommit() {
        // given
        AtomicInteger runs = new AtomicInteger();
        TransactionSynchronizationManager.initSynchronization();

        // when
        TransactionSynchronizationRegistrar.registerOrExecute(runs::incrementAndGet);

        // then
        assertThat(runs.get()).as("before commit").isZero();
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(runs.get()).as("after commit").isEqualTo(1);
    }

    @Test
    @DisplayName("UT registerOrExecute() when the transaction rolls back should never run the work")
    void registerOrExecute_whenTransactionRollsBack_shouldNeverRunWork() {
        // given
        AtomicInteger runs = new AtomicInteger();
        TransactionSynchronizationManager.initSynchronization();

        // when
        TransactionSynchronizationRegistrar.registerOrExecute(runs::incrementAndGet);
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.beforeCompletion();
            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }

        // then
        assertThat(runs.get()).isZero();
    }
}
