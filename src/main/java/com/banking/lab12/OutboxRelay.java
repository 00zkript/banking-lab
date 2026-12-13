package com.banking.lab12;

import com.banking.shared.KafkaGateway;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class OutboxRelay {

    private static final Logger LOG = Logger.getLogger(OutboxRelay.class);
    private final OutboxStore store;
    private final KafkaGateway gateway;
    private final String topic;

    public OutboxRelay(
        OutboxStore store,
        KafkaGateway gateway,
        @ConfigProperty(
            name = "lab12.topic",
            defaultValue = "lab12.sales"
        ) String topic
    ) {
        this.store = store;
        this.gateway = gateway;
        this.topic = topic;
    }

    @Scheduled(
        every = "${lab12.relay.every:1s}",
        identity = "lab12-relay",
        concurrentExecution = Scheduled.ConcurrentExecution.SKIP,
        skipExecutionIf = Scheduled.ApplicationNotRunning.class
    )
    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    public void tick() {
        for (int i = 0; i < 5; i++) {
            var claim = store.claim();
            if (claim.isEmpty()) return;
            deliver(claim.get());
        }
    }

    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    public boolean deliver(OutboxStore.Claim claim) {
        try {
            gateway.publish(topic, claim.key(), claim.payload());
        } catch (KafkaGateway.PublishFailed exception) {
            store.retry(claim);
            LOG.warnf(
                "Outbox send failed or uncertain: event=%s attempt=%d",
                claim.id(),
                claim.attempt()
            );
            return false;
        }
        return store.sent(claim);
    }
}
