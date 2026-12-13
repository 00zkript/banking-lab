package com.banking.lab13.events.port;

import java.util.*;

public interface PublicationQueue {
    Optional<Claim> claim();
    boolean finish(Claim claim, boolean published);
    View get(UUID eventId);

    record Claim(
        UUID eventId,
        UUID token,
        String key,
        String payload,
        int attempt
    ) {}

    record View(
        UUID eventId,
        UUID operationId,
        String state,
        int attempts,
        String lastError
    ) {}
}
