package io.github.dmitriyiliyov.oncebox.starter;

/**
 * Stops the {@code ScheduledExecutorService} that every oncebox job runs on, when the application context closes.
 */
public interface ScheduledExecutorServiceShutdownHook {

    /**
     * Stops accepting new runs and blocks until the running jobs finish. Jobs that outlive the wait are
     * interrupted and given a short time to write the outcome of their batch.
     */
    void shutdown();
}
