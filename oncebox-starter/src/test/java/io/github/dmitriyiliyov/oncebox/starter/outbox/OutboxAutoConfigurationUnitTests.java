package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.core.*;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxCleanUpScheduler;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxManager;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxRecoveryScheduler;
import io.github.dmitriyiliyov.oncebox.core.polling.OnceboxScheduleStrategy;
import io.github.dmitriyiliyov.oncebox.starter.*;
import io.github.dmitriyiliyov.oncebox.starter.DistributedLockPropertiesResolver.LockDurations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxAutoConfigurationUnitTests {

    private OutboxProperties props;
    private OutboxAutoConfiguration config;

    @Mock
    private ScheduledExecutorService executor;

    @Mock
    private OnceboxScheduleStrategyListenerSupplier scheduleStrategyListenerSupplier;

    @Mock
    private ContinuableTaskDecoratorSupplier continuableTaskDecoratorSupplier;

    @BeforeEach
    void setUp() {
        props = mock(OutboxProperties.class);
        config = new OutboxAutoConfiguration(props);
    }

    @Test
    @DisplayName("UT outboxRecoveryScheduler creates OutboxRecoveryScheduler")
    void outboxRecoveryScheduler_createsScheduler(@Mock OutboxManager manager) {
        OutboxProperties.StuckRecoveryProperties stuckRecoveryProperties = mock(OutboxProperties.StuckRecoveryProperties.class);
        when(stuckRecoveryProperties.getPolling()).thenReturn(mock(OnceboxProperties.PollingProperties.class));
        when(props.getStuckRecovery()).thenReturn(stuckRecoveryProperties);
        when(continuableTaskDecoratorSupplier.supply(anyString())).thenReturn(mock(ContinuableTaskDecorator.class));

        try (MockedStatic<OnceboxScheduleStrategyFactory> strategyFactory = mockStatic(OnceboxScheduleStrategyFactory.class)) {
            strategyFactory.when(() -> OnceboxScheduleStrategyFactory.create(any(), any(), any(), any()))
                    .thenReturn(mock(OnceboxScheduleStrategy.class));

            OnceboxScheduler scheduler = config.outboxRecoveryScheduler(
                    executor, scheduleStrategyListenerSupplier, manager, continuableTaskDecoratorSupplier
            );

            assertThat(scheduler).isInstanceOf(OutboxRecoveryScheduler.class);
        }
    }

    @Test
    @DisplayName("UT outboxCleanUpScheduler creates OutboxCleanUpScheduler")
    void outboxCleanUpScheduler_createsScheduler(@Mock OnceboxProperties outboxProperties,
                                                 @Mock OutboxManager manager,
                                                 @Mock DistributedLockRepository lockRepository) {
        OnceboxProperties.CleanUpProperties cleanUpProperties = mock(OnceboxProperties.CleanUpProperties.class);
        when(cleanUpProperties.getPolling()).thenReturn(mock(OnceboxProperties.PollingProperties.class));
        when(props.getCleanUp()).thenReturn(cleanUpProperties);
        when(outboxProperties.getWorkerId()).thenReturn(UUID.randomUUID());
        when(continuableTaskDecoratorSupplier.supply(anyString())).thenReturn(mock(ContinuableTaskDecorator.class));

        try (MockedStatic<OnceboxScheduleStrategyFactory> strategyFactory = mockStatic(OnceboxScheduleStrategyFactory.class)) {
            strategyFactory.when(() -> OnceboxScheduleStrategyFactory.create(any(), any(), any(), any()))
                    .thenReturn(mock(OnceboxScheduleStrategy.class));

            OnceboxScheduler scheduler = config.outboxCleanUpScheduler(
                    outboxProperties, executor, scheduleStrategyListenerSupplier, manager, lockRepository, continuableTaskDecoratorSupplier
            );

            assertThat(scheduler).isInstanceOf(OutboxCleanUpScheduler.class);
        }
    }

    @Test
    @DisplayName("UT outboxCleanUpJobCreateCommand() when durations are resolved should return the command the factory"
            + " creates for the job")
    void outboxCleanUpJobCreateCommand_whenDurationsAreResolved_shouldReturnCommandOfFactoryForTheJob(
            @Mock OnceboxProperties onceboxProperties,
            @Mock OnceboxRepositoryFactory repositoryFactory,
            @Mock OnceboxJobCreateCommand expected
    ) {
        // given
        OnceboxProperties.DistributedLockProperties distributedLock = mock(OnceboxProperties.DistributedLockProperties.class);
        OnceboxProperties.PollingProperties polling = mock(OnceboxProperties.PollingProperties.class);
        OnceboxProperties.CleanUpProperties cleanUp = mock(OnceboxProperties.CleanUpProperties.class);
        when(cleanUp.getPolling()).thenReturn(polling);
        when(props.getCleanUp()).thenReturn(cleanUp);
        when(onceboxProperties.getDistributedLock()).thenReturn(distributedLock);
        LockDurations durations = new LockDurations(1_000L, 5_000L);
        when(repositoryFactory.createOnceboxJobCreateCommand(
                OnceboxJob.OUTBOX_PROCESSED_CLEANUP.getJobName(), durations
        )).thenReturn(expected);

        try (MockedStatic<DistributedLockPropertiesResolver> resolver = mockStatic(DistributedLockPropertiesResolver.class)) {
            resolver.when(() -> DistributedLockPropertiesResolver.resolve(distributedLock, polling)).thenReturn(durations);

            // when
            OnceboxJobCreateCommand command = config.outboxCleanUpJobCreateCommand(onceboxProperties, repositoryFactory);

            // then
            assertThat(command).isSameAs(expected);
        }
    }
}
