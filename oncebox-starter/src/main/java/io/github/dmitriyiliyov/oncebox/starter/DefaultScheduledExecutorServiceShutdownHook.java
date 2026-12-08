package io.github.dmitriyiliyov.oncebox.starter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.ScheduledExecutorService;

import static io.github.dmitriyiliyov.oncebox.starter.OnceboxScheduledExecutorServiceConstants.*;

public class DefaultScheduledExecutorServiceShutdownHook implements ScheduledExecutorServiceShutdownHook {

    private static final Logger log = LoggerFactory.getLogger(DefaultScheduledExecutorServiceShutdownHook.class);
    private final ScheduledExecutorService shutdownTarget;

    public DefaultScheduledExecutorServiceShutdownHook(ScheduledExecutorService shutdownTarget) {
        this.shutdownTarget = Objects.requireNonNull(shutdownTarget, "shutdownTarget cannot be null");
    }

    @Override
    public void shutdown() {
        shutdownTarget.shutdown();
        try {
            if (shutdownTarget.awaitTermination(TIMEOUT, TIME_UNIT)) {
                log.debug("oncebox's ScheduledExecutorService shutdown gracefully");
            } else {
                log.warn(
                        "oncebox's ScheduledExecutorService didn't terminate within {} {}, forcing shutdown",
                        TIMEOUT, TIME_UNIT
                );
                shutdownTarget.shutdownNow();
                awaitForcedTermination();
            }
        } catch (InterruptedException e) {
            shutdownTarget.shutdownNow();
            awaitForcedTermination();
            log.error("oncebox's ScheduledExecutorService shutdown was interrupted, forcing shutdown", e);
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Gives interrupted workers a short time to write the outcome of their batch before the pool closes.
     */
    private void awaitForcedTermination() {
        try {
            if (shutdownTarget.awaitTermination(FINALIZING_TIMEOUT, TIME_UNIT)) {
                log.debug("oncebox's ScheduledExecutorService terminated after forced shutdown");
            } else {
                log.warn("""
                      oncebox's ScheduledExecutorService didn't terminate within {} {} after forced shutdown, \
                      events of the batches still in progress are left to stuck recovery""",
                        FINALIZING_TIMEOUT, TIME_UNIT
                );
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
