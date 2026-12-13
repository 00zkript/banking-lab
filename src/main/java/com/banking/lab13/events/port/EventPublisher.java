package com.banking.lab13.events.port;

public interface EventPublisher {
    boolean publish(PublicationQueue.Claim claim);
}
