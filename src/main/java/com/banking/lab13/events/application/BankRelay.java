package com.banking.lab13.events.application;

import com.banking.lab13.events.port.*;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class BankRelay {

    private final PublicationQueue queue;
    private final EventPublisher publisher;

    public BankRelay(PublicationQueue queue, EventPublisher publisher) {
        this.queue = queue;
        this.publisher = publisher;
    }

    @Scheduled(
        every = "${lab13.relay.every:1s}",
        identity = "lab13-relay",
        concurrentExecution = Scheduled.ConcurrentExecution.SKIP,
        skipExecutionIf = Scheduled.ApplicationNotRunning.class
    )
    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    public void tick() {
        for (int i = 0; i < 5; i++) {
            var claim = queue.claim();
            if (claim.isEmpty()) return;
            deliver(claim.get());
        }
    }

    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    public boolean deliver(PublicationQueue.Claim claim) {
        return queue.finish(claim, publisher.publish(claim));
    }
}
