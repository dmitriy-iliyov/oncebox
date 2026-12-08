package io.github.dmitriyiliyov.oncebox.starter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.concurrent.ScheduledExecutorService;

import static io.github.dmitriyiliyov.oncebox.starter.OnceboxScheduledExecutorServiceConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class DefaultScheduledExecutorServiceShutdownHookUnitTests {

    @AfterEach
    void clearInterruptFlag() {
        Thread.interrupted();
    }

    @Test
    @DisplayName("UT constructor should throw NullPointerException when shutdownTarget is null")
    public void constructor_whenShutdownTargetIsNull_shouldThrowNullPointerException() {
        // when / then
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> new DefaultScheduledExecutorServiceShutdownHook(null));

        assertEquals("shutdownTarget cannot be null", e.getMessage());
    }

    @Test
    @DisplayName("UT shutdown() should call shutdown() and awaitTermination() without forcing shutdown when executor terminates in time")
    public void shutdown_whenExecutorTerminatesInTime_shouldCallShutdownAndAwaitTerminationWithoutForcingShutdown() throws InterruptedException {
        // given
        ScheduledExecutorService executorMock = mock(ScheduledExecutorService.class);
        when(executorMock.awaitTermination(TIMEOUT, TIME_UNIT)).thenReturn(true);

        DefaultScheduledExecutorServiceShutdownHook hook =
                new DefaultScheduledExecutorServiceShutdownHook(executorMock);

        // when
        hook.shutdown();

        // then
        verify(executorMock).shutdown();
        verify(executorMock).awaitTermination(TIMEOUT, TIME_UNIT);
        verify(executorMock, never()).shutdownNow();
    }

    @Test
    @DisplayName("UT shutdown() should call shutdownNow() when awaitTermination() returns false")
    public void shutdown_whenAwaitTerminationReturnsFalse_shouldForceShutdown() throws InterruptedException {
        // given
        ScheduledExecutorService executorMock = mock(ScheduledExecutorService.class);
        when(executorMock.awaitTermination(TIMEOUT, TIME_UNIT)).thenReturn(false);

        DefaultScheduledExecutorServiceShutdownHook hook =
                new DefaultScheduledExecutorServiceShutdownHook(executorMock);

        // when
        hook.shutdown();

        // then
        verify(executorMock).shutdown();
        verify(executorMock).awaitTermination(TIMEOUT, TIME_UNIT);
        verify(executorMock).shutdownNow();
    }

    @Test
    @DisplayName("UT shutdown() should call shutdownNow() and interrupt current thread when InterruptedException is thrown")
    public void shutdown_whenInterruptedExceptionThrown_shouldForceShutdownAndInterruptCurrentThread() throws InterruptedException {
        // given
        ScheduledExecutorService executorMock = mock(ScheduledExecutorService.class);
        when(executorMock.awaitTermination(TIMEOUT, TIME_UNIT)).thenThrow(new InterruptedException());

        DefaultScheduledExecutorServiceShutdownHook hook =
                new DefaultScheduledExecutorServiceShutdownHook(executorMock);

        // when
        hook.shutdown();

        // then
        verify(executorMock).shutdown();
        verify(executorMock).awaitTermination(TIMEOUT, TIME_UNIT);
        verify(executorMock).shutdownNow();
        assertTrue(Thread.currentThread().isInterrupted());

        Thread.interrupted();
    }

    @Test
    @DisplayName("UT shutdown() when executor does not terminate in time should wait for interrupted workers after forcing shutdown")
    void shutdown_whenExecutorDoesNotTerminateInTime_shouldWaitForInterruptedWorkersAfterForcingShutdown()
            throws InterruptedException {
        // given
        ScheduledExecutorService executorMock = mock(ScheduledExecutorService.class);
        when(executorMock.awaitTermination(TIMEOUT, TIME_UNIT)).thenReturn(false);
        when(executorMock.awaitTermination(FINALIZING_TIMEOUT, TIME_UNIT)).thenReturn(true);
        DefaultScheduledExecutorServiceShutdownHook tested = new DefaultScheduledExecutorServiceShutdownHook(executorMock);

        // when
        tested.shutdown();

        // then
        InOrder inOrder = inOrder(executorMock);
        inOrder.verify(executorMock).shutdown();
        inOrder.verify(executorMock).awaitTermination(TIMEOUT, TIME_UNIT);
        inOrder.verify(executorMock).shutdownNow();
        inOrder.verify(executorMock).awaitTermination(FINALIZING_TIMEOUT, TIME_UNIT);
        verifyNoMoreInteractions(executorMock);
    }

    @Test
    @DisplayName("UT shutdown() when workers outlive forced shutdown should force shutdown only once")
    void shutdown_whenWorkersOutliveForcedShutdown_shouldForceShutdownOnlyOnce() throws InterruptedException {
        // given
        ScheduledExecutorService executorMock = mock(ScheduledExecutorService.class);
        when(executorMock.awaitTermination(TIMEOUT, TIME_UNIT)).thenReturn(false);
        when(executorMock.awaitTermination(FINALIZING_TIMEOUT, TIME_UNIT)).thenReturn(false);
        DefaultScheduledExecutorServiceShutdownHook tested = new DefaultScheduledExecutorServiceShutdownHook(executorMock);

        // when
        tested.shutdown();

        // then
        verify(executorMock, times(1)).shutdownNow();
        verify(executorMock).awaitTermination(FINALIZING_TIMEOUT, TIME_UNIT);
    }

    @Test
    @DisplayName("UT shutdown() when wait after forcing shutdown is interrupted should keep the interrupt flag")
    void shutdown_whenWaitAfterForcingShutdownIsInterrupted_shouldKeepInterruptFlag() throws InterruptedException {
        // given
        ScheduledExecutorService executorMock = mock(ScheduledExecutorService.class);
        when(executorMock.awaitTermination(TIMEOUT, TIME_UNIT)).thenReturn(false);
        when(executorMock.awaitTermination(FINALIZING_TIMEOUT, TIME_UNIT)).thenThrow(new InterruptedException());
        DefaultScheduledExecutorServiceShutdownHook tested = new DefaultScheduledExecutorServiceShutdownHook(executorMock);

        // when
        tested.shutdown();

        // then
        assertThat(Thread.interrupted()).as("interrupt flag after shutdown()").isTrue();
        verify(executorMock, times(1)).shutdownNow();
    }

    @Test
    @DisplayName("UT shutdown() when first wait is interrupted should still wait for interrupted workers and keep the flag")
    void shutdown_whenFirstWaitIsInterrupted_shouldStillWaitForInterruptedWorkersAndKeepInterruptFlag()
            throws InterruptedException {
        // given
        ScheduledExecutorService executorMock = mock(ScheduledExecutorService.class);
        when(executorMock.awaitTermination(TIMEOUT, TIME_UNIT)).thenThrow(new InterruptedException());
        when(executorMock.awaitTermination(FINALIZING_TIMEOUT, TIME_UNIT)).thenReturn(true);
        DefaultScheduledExecutorServiceShutdownHook tested = new DefaultScheduledExecutorServiceShutdownHook(executorMock);

        // when
        tested.shutdown();

        // then
        InOrder inOrder = inOrder(executorMock);
        inOrder.verify(executorMock).shutdownNow();
        inOrder.verify(executorMock).awaitTermination(FINALIZING_TIMEOUT, TIME_UNIT);
        assertThat(Thread.interrupted()).as("interrupt flag after shutdown()").isTrue();
    }
}
