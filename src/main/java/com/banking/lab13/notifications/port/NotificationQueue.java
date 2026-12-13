package com.banking.lab13.notifications.port;

import com.banking.shared.IntegrationEvent;
import java.util.*;

public interface NotificationQueue {
    boolean accept(IntegrationEvent event);
    Optional<Work> claim();
    boolean finish(Work work, boolean delivered);
    View get(UUID eventId);

    record Work(UUID eventId, UUID token, int attempt) {}

    record View(
        UUID eventId,
        UUID operationId,
        String state,
        int attempts,
        String lastError
    ) {}
}
