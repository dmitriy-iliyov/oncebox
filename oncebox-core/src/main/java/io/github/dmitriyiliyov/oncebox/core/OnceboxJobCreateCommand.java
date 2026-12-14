package io.github.dmitriyiliyov.oncebox.core;

/**
 * Writes the row of one clean-up job, with its lock durations, to {@code oncebox_jobs}.
 * <p>
 * Run on every application start, so changed durations reach a row that already exists.
 */
public interface OnceboxJobCreateCommand {
    
    /**
     * Inserts the job unlocked, or updates only the lock durations if the job already exists.
     * <p>
     * A lock another instance holds on the job stays with it.
     */
    void create();
}
