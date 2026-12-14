package io.github.dmitriyiliyov.oncebox.starter;

import io.github.dmitriyiliyov.oncebox.core.DistributedLockRepository;
import io.github.dmitriyiliyov.oncebox.core.OnceboxJobCreateCommand;
import io.github.dmitriyiliyov.oncebox.core.inbox.InboxRepository;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxRepository;
import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.OutboxDlqRepository;

/**
 * A factory for creating the repositories and the job commands required by the outbox and the inbox.
 * <p>
 * Implementations provide instances tailored to the database type.
 */
public interface OnceboxRepositoryFactory {

    /**
     * Creates the command that writes the row of a job to {@code oncebox_jobs}; the command is not run here.
     *
     * @param jobName       the unique name of the job.
     * @param lockDurations the lock durations of the job, in milliseconds.
     * @return              the created {@link OnceboxJobCreateCommand}.
     */
    OnceboxJobCreateCommand createOnceboxJobCreateCommand(
            String jobName,
            DistributedLockPropertiesResolver.LockDurations lockDurations
    );

    /**
     * Creates an instance of {@link OutboxRepository} for managing outbox events.
     *
     * @return the created {@link OutboxRepository}.
     */
    OutboxRepository createOutboxRepository();

    /**
     * Creates an instance of {@link OutboxDlqRepository} for managing dead-letter queue outbox events.
     *
     * @return the created {@link OutboxDlqRepository}.
     */
    OutboxDlqRepository createOutboxDlqRepository();

    /**
     * Creates an instance of {@link DistributedLockRepository} for managing distributed locks.
     *
     * @return the created {@link DistributedLockRepository}.
     */
    DistributedLockRepository createDistributedLockRepository();

    /**
     * Creates an instance of {@link InboxRepository} for managing the IDs of consumed events.
     *
     * @return the created {@link InboxRepository}.
     */
    InboxRepository createInboxRepository();
}
