package com.banking.lab13.notifications.application;

import com.banking.lab13.notifications.port.*;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

@ApplicationScoped
public class NotificationDispatcher {

    private static final Logger LOG = Logger.getLogger(
        NotificationDispatcher.class
    );
    private final NotificationQueue queue;
    private final NotificationProvider provider;

    public NotificationDispatcher(
        NotificationQueue queue,
        NotificationProvider provider
    ) {
        this.queue = queue;
        this.provider = provider;
    }

    @Scheduled(
        every = "${lab13.notifications.every:1s}",
        identity = "lab13-notifier",
        concurrentExecution = Scheduled.ConcurrentExecution.SKIP,
        skipExecutionIf = Scheduled.ApplicationNotRunning.class
    )
    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    public void tick() {
        for (int i = 0; i < 5; i++) {
            var work = queue.claim();
            if (work.isEmpty()) return;
            deliver(work.get());
        }
    }

    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    public boolean deliver(NotificationQueue.Work work) {
        boolean delivered;
        try {
            provider.deliver(work.eventId());
            delivered = true;
        } catch (NotificationProvider.Unavailable exception) {
            LOG.warnf(
                "Provider failure or uncertain delivery: event=%s attempt=%d",
                work.eventId(),
                work.attempt()
            );
            delivered = false;
        }
        return queue.finish(work, delivered) && delivered;
    }
}
