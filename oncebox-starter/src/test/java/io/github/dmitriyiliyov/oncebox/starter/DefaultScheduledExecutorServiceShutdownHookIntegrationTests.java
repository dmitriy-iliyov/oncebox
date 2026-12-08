package io.github.dmitriyiliyov.oncebox.starter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultScheduledExecutorServiceShutdownHookIntegrationTests {

    @Test
    @DisplayName("IT should gracefully terminate idle real ScheduledExecutorService")
    void shutdown_whenExecutorIsIdle_shouldTerminateGracefully() {
        // given
        ScheduledExecutorService executorService = Executors.newSingleThreadScheduledExecutor();
        DefaultScheduledExecutorServiceShutdownHook hook =
                new DefaultScheduledExecutorServiceShutdownHook(executorService);

        // when
        hook.shutdown();

        // then
        assertTrue(executorService.isShutdown());
        assertTrue(executorService.isTerminated());
    }

    @Test
    @DisplayName("IT should terminate real ScheduledExecutorService after a pending task completes")
    void shutdown_whenExecutorHasQuicklyCompletingTask_shouldTerminateAfterTaskCompletion() {
        // given
        ScheduledExecutorService executorService = Executors.newSingleThreadScheduledExecutor();
        AtomicBoolean taskExecuted = new AtomicBoolean(false);

        executorService.schedule(() -> taskExecuted.set(true), 50, TimeUnit.MILLISECONDS);

        DefaultScheduledExecutorServiceShutdownHook hook =
                new DefaultScheduledExecutorServiceShutdownHook(executorService);

        // when
        hook.shutdown();

        // then
        assertTrue(executorService.isShutdown());
        assertTrue(executorService.isTerminated());
        assertTrue(taskExecuted.get(), "Pending task should have been executed before shutdown completed");
    }

    @Test
    @DisplayName("IT should shut down real ScheduledExecutorService that has a blocking task via forced shutdown")
    void shutdown_whenExecutorHasBlockingTask_shouldForceShutdown() throws InterruptedException {
        // given
        ScheduledExecutorService executorService = Executors.newSingleThreadScheduledExecutor();

        executorService.submit(() -> {
            try {
                Thread.sleep(Long.MAX_VALUE);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        Thread.sleep(50);

        DefaultScheduledExecutorServiceShutdownHook hook =
                new DefaultScheduledExecutorServiceShutdownHook(executorService);

        // when
        hook.shutdown();

        // then
        assertTrue(executorService.isShutdown());
    }

    // Waits out TIMEOUT (60 s) before the hook forces shutdown, as the blocking-task case above does
    @Test
    @DisplayName("IT shutdown() when interrupted worker finishes its write should return only after the write is done")
    void shutdown_whenInterruptedWorkerFinishesItsWrite_shouldReturnOnlyAfterWriteIsDone() throws InterruptedException {
        // given
        ScheduledExecutorService executorService = Executors.newSingleThreadScheduledExecutor();
        CountDownLatch started = new CountDownLatch(1);
        AtomicBoolean written = new AtomicBoolean(false);
        executorService.submit(() -> {
            started.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (InterruptedException e) {
                // stands in for finalizeBatch: a short write after the wait for confirms was interrupted
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(300));
                written.set(true);
            }
        });
        assertThat(started.await(5, TimeUnit.SECONDS)).as("worker started").isTrue();
        DefaultScheduledExecutorServiceShutdownHook tested = new DefaultScheduledExecutorServiceShutdownHook(executorService);

        // when
        tested.shutdown();

        // then
        assertThat(written.get()).as("write of the interrupted worker done when shutdown() returns").isTrue();
        assertThat(executorService.isTerminated()).as("executor terminated").isTrue();
    }
}
