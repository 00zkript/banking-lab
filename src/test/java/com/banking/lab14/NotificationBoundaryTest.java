package com.banking.lab14;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.banking.lab13.notifications.application.NotificationDispatcher;
import com.banking.lab13.notifications.port.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationBoundaryTest {

    @Test
    void givenProviderFailureWhenDispatchingThenDurableWorkIsNotMarkedDelivered() {
        NotificationQueue queue = mock(NotificationQueue.class);
        NotificationProvider provider = mock(NotificationProvider.class);
        var work = new NotificationQueue.Work(
            UUID.randomUUID(),
            UUID.randomUUID(),
            1
        );
        willThrow(
            new NotificationProvider.Unavailable("Simulated dependency failure")
        )
            .given(provider)
            .deliver(work.eventId());
        given(queue.finish(work, false)).willReturn(true);

        assertFalse(new NotificationDispatcher(queue, provider).deliver(work));

        then(provider).should().deliver(work.eventId());
        then(queue).should().finish(work, false);
        verifyNoMoreInteractions(provider, queue);
    }

    @Test
    void givenSuccessfulSendWithLostLeaseWhenFinishingThenNoLocalSuccessIsClaimed() {
        NotificationQueue queue = mock(NotificationQueue.class);
        NotificationProvider provider = mock(NotificationProvider.class);
        var work = new NotificationQueue.Work(
            UUID.randomUUID(),
            UUID.randomUUID(),
            2
        );
        given(queue.finish(work, true)).willReturn(false);

        assertFalse(new NotificationDispatcher(queue, provider).deliver(work));

        var order = inOrder(provider, queue);
        order.verify(provider).deliver(work.eventId());
        order.verify(queue).finish(work, true);
        verifyNoMoreInteractions(provider, queue);
    }
}
