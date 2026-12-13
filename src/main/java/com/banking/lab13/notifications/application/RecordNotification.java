package com.banking.lab13.notifications.application;

import com.banking.lab13.notifications.port.NotificationQueue;
import com.banking.shared.IntegrationEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class RecordNotification {

    private final NotificationQueue queue;

    public RecordNotification(NotificationQueue queue) {
        this.queue = queue;
    }

    @Transactional
    public boolean accept(IntegrationEvent event) {
        return queue.accept(event);
    }
}
